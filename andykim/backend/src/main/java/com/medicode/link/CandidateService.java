package com.medicode.link;

import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.stdcode.StdModels.StdRow;
import com.medicode.stdcode.StdModels.StdVersion;
import com.medicode.stdcode.StdService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * 코드로 연결되지 않은 품목의 후보 제시 (MDC-011).
 * <p>
 * 심평원 표준코드에는 영문 성분명이 없어서, 병원 영문 성분명을 한글 성분명으로 바꾼 뒤 제품명에서 찾는다.
 * <ol>
 *   <li>성분명 정규화: 소문자, 괄호·숫자·제형 단어 제거 → 앞 두 단어(없으면 한 단어)를 열쇠로 쓴다</li>
 *   <li>한글 성분명: ① 이미 연결된 품목에서 배운 사전(영문 성분명 ↔ 심평원 제품명 괄호 안 성분) ② 원료 약품 기본 사전</li>
 *   <li>점수: 성분명 일치 50 + 포장 규격 숫자 같음 40(비슷하면 15) + 주성분 표기 10 + 원료 제품 10 + 농도 같음 10
 *       + 급여 품목인데 제품코드 있음 5</li>
 * </ol>
 * 후보는 보여 주기만 하고 자동으로 연결하지 않는다. 담당자가 고르면 연결 변경 제안(MDC-012)으로 승인함에 간다.
 */
@Service
public class CandidateService {

    static final int TOP = 5;

    /** 원료 약품 기본 사전 (영문 → 심평원 제품명에 쓰이는 한글 성분명). 연결된 품목에서 배우지 못하는 이름을 채운다. */
    static final Map<String, List<String>> BASE = Map.ofEntries(
        Map.entry("acetic acid", List.of("빙초산", "아세트산")),
        Map.entry("peracetic acid", List.of("과아세트산")),
        Map.entry("carboxymethylcellulose", List.of("카르복시메틸셀룰로오스", "카르멜로오스")),
        Map.entry("potassium chloride", List.of("염화칼륨")),
        Map.entry("sodium chloride", List.of("염화나트륨")),
        Map.entry("sodium bicarbonate", List.of("탄산수소나트륨")),
        Map.entry("lactose", List.of("유당")),
        Map.entry("sugar", List.of("백당")),
        Map.entry("allergen", List.of("알레르겐")),
        Map.entry("calamine", List.of("칼라민")),
        Map.entry("ethyl alcohol", List.of("에탄올")),
        Map.entry("glycerin", List.of("글리세린")),
        Map.entry("mannitol", List.of("만니톨")),
        Map.entry("mineral oil", List.of("유동파라핀")),
        Map.entry("vaselin", List.of("바셀린")),
        Map.entry("vaseline", List.of("바셀린")));

    /** 성분명이 아닌 단어 (제형·포장·단위·용도). */
    private static final Set<String> STOP = Set.of("inj", "injection", "tab", "tablet", "cap", "capsule", "for", "oph", "solution",
        "sol", "spray", "powder", "lotion", "ext", "extract", "amp", "vial", "via", "btl", "bt", "bag", "pk", "box", "ml", "mg", "g",
        "l", "kg", "set", "ea", "cream", "oint", "ointment", "syrup", "susp", "gel", "inhalation", "na", "and", "with", "oral", "soln", "ir", "meq", "iu", "mci", "cm");
    /** 한 단어만으로는 성분을 가릴 수 없는 말 (sodium·chloride 등). */
    private static final Set<String> GENERIC = Set.of("sodium", "potassium", "calcium", "magnesium", "chloride", "acid", "ethyl",
        "mineral", "hydrochloride", "sulfate", "phosphate", "acetate", "alcohol", "oil", "water");
    /** 제품명 괄호 안 한글 중 성분이 아닌 말. */
    private static final Set<String> KO_STOP = Set.of("원료", "수출용", "일회용", "무보존제", "고위험", "멸균", "소포장", "주사용수");
    private static final Pattern PAREN_KO = Pattern.compile("\\(([가-힣ㆍ·\\s]{2,20})\\)");
    private static final Pattern AMOUNT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(킬로그램|밀리그램|밀리리터|그램|리터|kg|mg|ml|g|l)(?![a-z가-힣])",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%");

    private final CandidateMapper mapper;
    private final BidMapper bids;
    private final StdService std;
    private volatile Cache cache;

    public CandidateService(CandidateMapper mapper, BidMapper bids, StdService std) {
        this.mapper = mapper;
        this.bids = bids;
        this.std = std;
    }

    public record Candidate(String code, String stdCode, String productName, String company, String spec,
                            boolean hasProductCode, int score, List<String> reasons) {
    }

    /** 미연결 품목 한 줄: 품목, 찾아 본 한글 성분명, 상위 후보. */
    public record Unlinked(HospItem item, List<String> terms, List<Candidate> candidates) {
        public Candidate best() {
            return candidates.isEmpty() ? null : candidates.get(0);
        }
    }

    private record Cache(String key, List<Unlinked> rows) {
    }

    public int count() {
        return mapper.unlinkedCount();
    }

    /** 미연결 품목 전체와 후보. 표준코드 판과 미연결 목록이 같으면 앞서 계산한 결과를 다시 쓴다. */
    public List<Unlinked> unlinked() {
        StdVersion v = std.current();
        List<String> codes = mapper.unlinkedCodes();
        String key = (v == null ? "-" : v.versionId) + "|" + String.join(",", codes);
        Cache c = cache;
        if (c != null && c.key.equals(key)) {
            return c.rows;
        }
        List<Unlinked> rows = compute(v, codes);
        cache = new Cache(key, rows);
        return rows;
    }

    public Unlinked of(String hospCode) {
        return unlinked().stream().filter(u -> u.item.hospCode.equals(hospCode)).findFirst().orElse(null);
    }

    private List<Unlinked> compute(StdVersion v, List<String> codes) {
        Map<String, Set<String>> learned = learn(mapper.linkedNames());
        List<HospItem> items = new ArrayList<>();
        Map<String, List<String>> termsOf = new LinkedHashMap<>();
        Set<String> all = new LinkedHashSet<>();
        for (String code : codes) {
            HospItem it = bids.item(code);
            if (it == null) {
                continue;
            }
            items.add(it);
            List<String> terms = koreanTerms(it.ingredient, learned);
            termsOf.put(code, terms);
            all.addAll(terms);
        }
        List<StdRow> rows = (v == null || all.isEmpty()) ? List.of() : mapper.byNameTerms(v.versionId, new ArrayList<>(all));
        List<Unlinked> out = new ArrayList<>();
        for (HospItem it : items) {
            List<String> terms = termsOf.get(it.hospCode);
            out.add(new Unlinked(it, terms, rank(it, terms, rows)));
        }
        return out;
    }

    /** 이미 연결된 품목에서 영문 성분 열쇠 → 한글 성분명(제품명 괄호 안)을 배운다. */
    static Map<String, Set<String>> learn(List<CandidateMapper.Pair> pairs) {
        Map<String, Set<String>> out = new HashMap<>();
        for (CandidateMapper.Pair p : pairs) {
            List<String> keys = keys(p.en);
            if (keys.isEmpty() || p.ko == null) {
                continue;
            }
            Matcher m = PAREN_KO.matcher(p.ko);
            while (m.find()) {
                String ko = m.group(1).replaceAll("\\s+", "").replaceAll("(수화물|무수물)$", "");
                if (ko.length() >= 2 && !KO_STOP.contains(ko)) {
                    out.computeIfAbsent(keys.get(0), k -> new LinkedHashSet<>()).add(ko);
                }
            }
        }
        return out;
    }

    /** 영문 성분명 → 비교 열쇠 (두 단어 열쇠, 일반적이지 않으면 한 단어 열쇠). */
    static List<String> keys(String ingredient) {
        if (ingredient == null) {
            return List.of();
        }
        String s = ingredient.toLowerCase(Locale.ROOT)
            .replaceAll("\\([^)]*\\)", " ")
            .replace("sod.", "sodium ").replace("pot.", "potassium ");
        List<String> words = new ArrayList<>();
        for (String w : s.split("[^a-z\\-]+")) {
            w = w.replaceAll("^[dl]-", "").replaceAll("^-+|-+$", "");
            if (w.length() >= 2 && !STOP.contains(w)) {
                words.add(w);
            }
        }
        List<String> keys = new ArrayList<>();
        if (words.size() >= 2) {
            keys.add(words.get(0) + " " + words.get(1));
        }
        if (!words.isEmpty() && !GENERIC.contains(words.get(0))) {
            keys.add(words.get(0));
        }
        return keys;
    }

    /** 찾아 볼 한글 성분명: 두 단어 열쇠로 먼저 찾고, 없으면 한 단어 열쇠로. */
    static List<String> koreanTerms(String ingredient, Map<String, Set<String>> learned) {
        Set<String> out = new LinkedHashSet<>();
        for (String k : keys(ingredient)) {
            out.addAll(BASE.getOrDefault(k, List.of()));
            out.addAll(learned.getOrDefault(k, Set.of()));
            if (!out.isEmpty()) {
                break;
            }
        }
        return new ArrayList<>(out);
    }

    /** 후보 점수를 매겨 보험코드(없으면 표준코드 9자리)별 상위 5개를 고른다. */
    static List<Candidate> rank(HospItem it, List<String> terms, List<StdRow> rows) {
        if (terms.isEmpty()) {
            return List.of();
        }
        double[] pack = amount(it.spec);
        String pct = firstPercent(it.ingredient);
        Map<String, Candidate> best = new LinkedHashMap<>();
        for (StdRow r : rows) {
            if (r.productName == null) {
                continue;
            }
            String term = terms.stream().filter(t -> contains(r.productName, t)).findFirst().orElse(null);
            if (term == null || (r.transferEnd != null && !r.transferEnd.isBlank() && !r.transferEnd.startsWith("9999"))) {
                continue;
            }
            int score = 50;
            List<String> why = new ArrayList<>();
            why.add("성분 '" + term + "' 일치");
            double[] rs = amount(r.spec);
            if (pack != null && rs != null && pack[1] == rs[1]) {
                double ratio = Math.max(pack[0], rs[0]) / Math.max(1e-9, Math.min(pack[0], rs[0]));
                if (ratio < 1.0001) {
                    score += 40;
                    why.add("규격 같음 (" + r.spec + " = " + it.spec + ")");
                } else if (ratio <= 2) {
                    score += 15;
                    why.add("규격 비슷 (" + r.spec + " · " + it.spec + ")");
                }
            }
            if (r.productName.contains("(" + term + ")") || r.productName.contains(term + "(원료)") || r.productName.endsWith(term)) {
                score += 10;
                why.add("주성분으로 표기");
            }
            if (it.groupName != null && it.groupName.contains("원료") && r.productName.contains("원료")) {
                score += 10;
                why.add("원료 제품 (병원 입찰그룹도 원료)");
            }
            if (pct != null && r.productName.contains(pct + "%")) {
                score += 10;
                why.add("농도 " + pct + "% 같음");
            }
            boolean hasProduct = r.productCode != null && !r.productCode.isBlank();
            if (hasProduct && "급여".equals(it.payType)) {
                score += 5;
                why.add("급여 품목 · 보험코드 있음");
            }
            String code = hasProduct ? r.productCode : r.std9;
            Candidate c = new Candidate(code, r.stdCode, r.productName, r.company, r.spec, hasProduct, score, why);
            Candidate prev = best.get(code);
            if (prev == null || c.score > prev.score) {
                best.put(code, c);
            }
        }
        return best.values().stream()
            .sorted(Comparator.comparingInt(Candidate::score).reversed().thenComparing(Candidate::productName))
            .limit(TOP).toList();
    }

    /** 제품명에 성분명이 있는지. 더 긴 다른 성분명의 일부로만 나오면 아니다 (아세트산 ⊂ 과아세트산). */
    static boolean contains(String name, String term) {
        String n = name;
        for (List<String> ks : BASE.values()) {
            for (String longer : ks) {
                if (longer.length() > term.length() && longer.contains(term)) {
                    n = n.replace(longer, "");
                }
            }
        }
        return n.contains(term);
    }

    /** 규격의 첫 양을 [값, 종류(1=무게 g, 2=부피 ml)]로. "25KG/BOX" → [25000, 1], "875밀리리터" → [875, 2]. */
    static double[] amount(String spec) {
        if (spec == null) {
            return null;
        }
        Matcher m = AMOUNT.matcher(spec);
        if (!m.find()) {
            return null;
        }
        double n = Double.parseDouble(m.group(1));
        return switch (m.group(2).toLowerCase(Locale.ROOT)) {
            case "킬로그램", "kg" -> new double[] {n * 1000, 1};
            case "그램", "g" -> new double[] {n, 1};
            case "밀리그램", "mg" -> new double[] {n / 1000, 1};
            case "리터", "l" -> new double[] {n * 1000, 2};
            default -> new double[] {n, 2};
        };
    }

    private static String firstPercent(String s) {
        if (s == null) {
            return null;
        }
        Matcher m = PERCENT.matcher(s);
        return m.find() ? m.group(1) : null;
    }
}

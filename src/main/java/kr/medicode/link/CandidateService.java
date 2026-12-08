package kr.medicode.link;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 코드로 연결되지 않은 품목의 후보 제시(MDC-011). 김형준 버전 CandidateService 를 우리 표(item_link·std_code)에 맞춰 옮겼다.
 * <p>
 * 심평원 표준코드에는 영문 성분명이 없어서, 병원 영문 성분명을 한글 성분명으로 바꾼 뒤 제품명에서 찾는다.
 * <ol>
 *   <li>성분명 정규화: 소문자, 괄호·숫자·제형 단어를 빼고 앞 두 단어(없으면 한 단어)를 열쇠로 쓴다</li>
 *   <li>한글 성분명: ① 이미 연결된 품목에서 배운 사전(영문 성분명 ↔ 심평원 제품명 괄호 안 성분) ② 원료 약품 기본 사전</li>
 *   <li>점수: 성분명 일치 50 + 포장 규격 같음 40(두 배 안이면 15) + 주성분 표기 10 + 원료 제품 10 + 농도 같음 10</li>
 * </ol>
 * 후보는 보여 주기만 하고 자동으로 연결하지 않는다. 담당자가 고르면 연결 변경 제안(MDC-012)으로 승인함에 간다.
 */
@Service
@Transactional(readOnly = true)
public class CandidateService {

    static final int TOP = 5;

    /** 원료 약품 기본 사전(영문 → 심평원 제품명에 쓰이는 한글 성분명). 연결된 품목에서 배우지 못하는 이름을 채운다 */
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

    /** 성분명이 아닌 단어(제형·포장·단위·용도) */
    private static final Set<String> STOP = Set.of("inj", "injection", "tab", "tablet", "cap", "capsule", "for", "oph",
            "solution", "sol", "spray", "powder", "lotion", "ext", "extract", "amp", "vial", "via", "btl", "bt", "bag", "pk",
            "box", "ml", "mg", "g", "l", "kg", "set", "ea", "cream", "oint", "ointment", "syrup", "susp", "gel", "inhalation",
            "na", "and", "with", "oral", "soln", "ir", "meq", "iu", "mci", "cm");
    /** 한 단어만으로는 성분을 가릴 수 없는 말 */
    private static final Set<String> GENERIC = Set.of("sodium", "potassium", "calcium", "magnesium", "chloride", "acid",
            "ethyl", "mineral", "hydrochloride", "sulfate", "phosphate", "acetate", "alcohol", "oil", "water");
    /** 제품명 괄호 안 한글 중 성분이 아닌 말 */
    private static final Set<String> KO_STOP = Set.of("원료", "수출용", "일회용", "무보존제", "고위험", "멸균", "소포장", "주사용수");
    private static final Pattern PAREN_KO = Pattern.compile("\\(([가-힣ㆍ·\\s]{2,20})\\)");
    private static final Pattern AMOUNT = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(킬로그램|밀리그램|밀리리터|그램|리터|kg|mg|ml|g|l)(?![a-z가-힣])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%");

    /** 후보 하나. code 는 제품코드(없으면 표준코드 4~12자리) */
    public record Candidate(String code, String stdCode, String productName, String company, String spec,
                            boolean hasProductCode, int score, List<String> reasons) {

        /**
         * 후보의 세기를 말로(12-07 흐름 점검 U-15). 실데이터에서 원료(유당 25KG)에 당뇨약(…무수유당혼합물, 50점)처럼
         * 성분 이름만 같은 다른 제품이 "가장 높은 후보"로 보여 믿기 어려웠다.
         * 90점 이상 = 성분 + 규격까지 맞음, 65점 이상 = 성분 + 규격 비슷·농도 등, 그 아래 = 성분 이름만 맞음.
         */
        @com.fasterxml.jackson.annotation.JsonProperty   // /app 후보 표에도 같은 말로 보낸다
        public String strength() {
            return score >= 90 ? "유력" : score >= 65 ? "참고" : "이름만 비슷";
        }

        public boolean weak() {
            return score < 65;
        }
    }

    /** 미연결 품목 한 줄: 품목, 찾아 본 한글 성분명, 상위 후보 */
    public record Unlinked(CandidateMapper.Target item, List<String> terms, List<Candidate> candidates) {

        public Candidate best() {
            return candidates.isEmpty() ? null : candidates.get(0);
        }
    }

    private final CandidateMapper mapper;

    public CandidateService(CandidateMapper mapper) {
        this.mapper = mapper;
    }

    /** 지난번 계산 결과와 그때의 상태(현재 판·연결·품목·표준코드 행). 상태가 같으면 다시 세지 않는다 */
    private record Cached(String key, List<Unlinked> value) {
    }

    private volatile Cached cache;

    /**
     * 연결 없음 품목 모두와 후보(현재 판이 없으면 후보 없이).
     * 제품명 LIKE 검색이 현재 판 30만 행을 훑어 3초쯤 걸려서(12-07 리허설), 상태가 그대로면 지난 결과를 쓴다.
     */
    public List<Unlinked> unlinked() {
        String key = mapper.stateKey();
        Cached c = cache;
        if (c != null && key != null && key.equals(c.key())) {
            return c.value();
        }
        List<Unlinked> value = compute();
        cache = new Cached(key, value);
        return value;
    }

    private List<Unlinked> compute() {
        List<CandidateMapper.Target> items = mapper.unlinked();
        Long v = mapper.currentVersionId();
        if (items.isEmpty() || v == null) {
            return items.stream().map(t -> new Unlinked(t, List.of(), List.of())).toList();
        }
        Map<String, Set<String>> learned = learn(mapper.linkedNames(v));
        Map<Long, List<String>> termsOf = new LinkedHashMap<>();
        Set<String> all = new LinkedHashSet<>();
        for (CandidateMapper.Target t : items) {
            List<String> terms = koreanTerms(t.ingredient(), learned);
            termsOf.put(t.itemId(), terms);
            all.addAll(terms);
        }
        List<CandidateMapper.Std> rows = all.isEmpty() ? List.of() : mapper.byNameTerms(v, new ArrayList<>(all));
        return items.stream().map(t -> new Unlinked(t, termsOf.get(t.itemId()), rank(t, termsOf.get(t.itemId()), rows)))
                .toList();
    }

    /** 품목 하나(연결 없음이 아니면 빈 값) */
    public Optional<Unlinked> of(long itemId) {
        // 연결된 품목(대부분)은 후보를 셀 필요가 없다. 품목 화면 연결 탭이 매번 3초씩 기다리던 것을 막는다
        if (mapper.countUnlinked(itemId) == 0) {
            return Optional.empty();
        }
        return unlinked().stream().filter(u -> u.item().itemId() == itemId).findFirst();
    }

    /** 이미 연결된 품목에서 영문 성분 열쇠 → 한글 성분명(제품명 괄호 안)을 배운다 */
    static Map<String, Set<String>> learn(List<CandidateMapper.Pair> pairs) {
        Map<String, Set<String>> out = new HashMap<>();
        for (CandidateMapper.Pair p : pairs) {
            List<String> keys = keys(p.en());
            if (keys.isEmpty() || p.ko() == null) {
                continue;
            }
            Matcher m = PAREN_KO.matcher(p.ko());
            while (m.find()) {
                String ko = m.group(1).replaceAll("\\s+", "").replaceAll("(수화물|무수물)$", "");
                if (ko.length() >= 2 && !KO_STOP.contains(ko)) {
                    out.computeIfAbsent(keys.get(0), k -> new LinkedHashSet<>()).add(ko);
                }
            }
        }
        return out;
    }

    /** 영문 성분명 → 비교 열쇠(두 단어 열쇠, 일반적인 말이 아니면 한 단어 열쇠도) */
    static List<String> keys(String ingredient) {
        if (ingredient == null) {
            return List.of();
        }
        String s = ingredient.toLowerCase(Locale.ROOT).replaceAll("\\([^)]*\\)", " ")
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

    /** 찾아 볼 한글 성분명: 두 단어 열쇠로 먼저 찾고, 없으면 한 단어 열쇠로 */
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

    /** 후보 점수를 매겨 코드별 가장 높은 것만 남기고 상위 5개 */
    static List<Candidate> rank(CandidateMapper.Target it, List<String> terms, List<CandidateMapper.Std> rows) {
        if (terms == null || terms.isEmpty()) {
            return List.of();
        }
        double[] pack = amount(it.spec());
        String pct = firstPercent(it.ingredient());
        Map<String, Candidate> best = new LinkedHashMap<>();
        for (CandidateMapper.Std r : rows) {
            if (r.productName() == null) {
                continue;
            }
            String term = terms.stream().filter(t -> contains(r.productName(), t)).findFirst().orElse(null);
            if (term == null) {
                continue;
            }
            int score = 50;
            List<String> why = new ArrayList<>();
            why.add("성분 '" + term + "' 일치");
            double[] rs = amount(r.spec());
            if (pack != null && rs != null && pack[1] == rs[1]) {
                double ratio = Math.max(pack[0], rs[0]) / Math.max(1e-9, Math.min(pack[0], rs[0]));
                if (ratio < 1.0001) {
                    score += 40;
                    why.add("규격 같음 (" + r.spec() + " = " + it.spec() + ")");
                } else if (ratio <= 2) {
                    score += 15;
                    why.add("규격 비슷 (" + r.spec() + " · " + it.spec() + ")");
                }
            }
            String n = r.productName();
            if (n.contains("(" + term + ")") || n.contains(term + "(원료)") || n.endsWith(term)) {
                score += 10;
                why.add("주성분으로 표기");
            }
            if (it.bidGroup() != null && it.bidGroup().contains("원료") && n.contains("원료")) {
                score += 10;
                why.add("원료 제품 (병원 입찰그룹도 원료)");
            }
            if (pct != null && n.contains(pct + "%")) {
                score += 10;
                why.add("농도 " + pct + "% 같음");
            }
            boolean hasProduct = r.productCode() != null && !r.productCode().isBlank();
            String code = hasProduct ? r.productCode() : r.std9();
            Candidate c = new Candidate(code, r.stdCode(), n, r.company(), r.spec(), hasProduct, score, List.copyOf(why));
            Candidate prev = best.get(code);
            if (prev == null || c.score() > prev.score()) {
                best.put(code, c);
            }
        }
        return best.values().stream()
                .sorted(Comparator.comparingInt(Candidate::score).reversed().thenComparing(Candidate::productName))
                .limit(TOP).toList();
    }

    /** 제품명에 성분명이 있는지. 더 긴 다른 성분명의 일부로만 나오면 아니다(아세트산 ⊂ 과아세트산) */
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

    /** 규격의 첫 양을 [값, 종류(1=무게 g, 2=부피 ml)]로. "25KG/BOX" → [25000, 1], "875밀리리터" → [875, 2] */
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

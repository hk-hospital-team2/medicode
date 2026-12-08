package kr.medicode.check;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import kr.medicode.check.CheckRecords.Finding;
import kr.medicode.check.CheckRecords.StdRow;
import kr.medicode.check.CheckRecords.Subject;

/**
 * 점검 규칙(MDC-013~019). 품목의 보험코드에 맞는 표준코드 행(연결 순서와 같게 ① 제품코드 → ②-1 대표코드 → ②-2 포장코드)을
 * 보고 판정한다. DB는 읽지 않는다(CheckService 가 행을 모아 넘긴다).
 * <ul>
 *   <li>CHK-001: 보험코드가 9자리 숫자가 아님(내역서 '없음', 빈칸 등)</li>
 *   <li>CHK-002: 9자리인데 기준 판 어디에도 없음</li>
 *   <li>CHK-003: 맞는 포장이 모두 취소. 취소일이 처음 나온 공고일보다 앞이면 우선 검토(URGENT), 아니면 공고 후(AFTER)</li>
 *   <li>CHK-004: 맞는 포장이 모두 양도양수 종료(기준일까지). 종료일이 공고일 이후면 공고 후(AFTER), 앞인데 입찰 후보에
 *       다른 코드가 있으면 전환 중(SWITCHING), 없으면 우선 검토(URGENT). 후속 코드도 고른다({@link #successor})</li>
 *   <li>CHK-005: 같은 보험코드를 쓰는 원내코드가 둘 이상(그룹 = 그 보험코드)</li>
 *   <li>CHK-006: 같은 원내코드인데 공고마다 '표준코드' 열 값이 다름(빈칸은 비교에서 뺌)</li>
 *   <li>CHK-010: 심평원 특수관리 구분이 마약(한외마약 제외)인데 병원 입찰그룹에 '마약'이 없음.
 *       반대로 병원은 마약인데 심평원은 다른 특수관리(향정 등)면 참고(INFO)로 남긴다</li>
 *   <li>CHK-012(참고): 병원 규격의 숫자가 맞는 표준코드 행들의 규격·제품명 숫자와 하나도 겹치지 않음. 대시보드 문제 건수에서 뺀다</li>
 * </ul>
 * CHK-006·010·012 판정 방식은 김형준 버전(CheckEngine)을 옮겼다.
 */
final class CheckRules {

    static final List<String> RULES = List.of("CHK-001", "CHK-002", "CHK-003", "CHK-004", "CHK-005", "CHK-006", "CHK-010",
            "CHK-012");

    private static final Pattern NUM = Pattern.compile("\\d+(?:\\.\\d+)?");

    private CheckRules() {
    }

    /** 품목마다 맞는 표준코드 행: 제품코드로 맞은 행이 있으면 그것만, 없으면 대표코드, 그다음 포장코드 */
    static Map<Long, List<StdRow>> cascade(List<StdRow> rows) {
        Map<Long, Map<String, List<StdRow>>> byItem = new LinkedHashMap<>();
        for (StdRow r : rows) {
            byItem.computeIfAbsent(r.itemId(), k -> new TreeMap<>()).computeIfAbsent(r.via(), k -> new ArrayList<>()).add(r);
        }
        Map<Long, List<StdRow>> out = new LinkedHashMap<>();
        byItem.forEach((item, vias) -> {
            for (String via : List.of("P", "R", "S")) {
                if (vias.containsKey(via)) {
                    out.put(item, vias.get(via));
                    return;
                }
            }
        });
        return out;
    }

    static List<Finding> chk001(List<Subject> subjects) {
        List<Finding> out = new ArrayList<>();
        for (Subject s : subjects) {
            if (s.code() == null) {
                String raw = s.insCodeRaw() == null ? "(빈칸)" : s.insCodeRaw();
                out.add(new Finding("CHK-001", s.itemId(), "", raw, detail("raw", raw), null));
            }
        }
        return out;
    }

    static List<Finding> chk002(List<Subject> subjects, Map<Long, List<StdRow>> linked) {
        List<Finding> out = new ArrayList<>();
        for (Subject s : subjects) {
            if (s.code() != null && !linked.containsKey(s.itemId())) {
                out.add(new Finding("CHK-002", s.itemId(), "", s.code(), detail("code", s.code()), null));
            }
        }
        return out;
    }

    static boolean allCancelled(List<StdRow> rows) {
        return !rows.isEmpty() && rows.stream().allMatch(r -> r.cancelDate() != null);
    }

    static List<Finding> chk003(List<Subject> subjects, Map<Long, List<StdRow>> linked) {
        List<Finding> out = new ArrayList<>();
        for (Subject s : subjects) {
            List<StdRow> rows = linked.get(s.itemId());
            if (rows == null || !allCancelled(rows)) {
                continue;
            }
            LocalDate cancel = rows.stream().map(StdRow::cancelDate).max(Comparator.naturalOrder()).orElseThrow();
            boolean before = s.noticeDate() != null && cancel.isBefore(s.noticeDate());
            Map<String, Object> d = detail("code", s.code());
            d.put("cancelDate", cancel.toString());
            d.put("noticeNo", s.noticeNo());
            d.put("noticeDate", String.valueOf(s.noticeDate()));
            d.put("packs", rows.size());
            d.put("productName", rows.get(0).productName());
            out.add(new Finding("CHK-003", s.itemId(), "", s.code() + "|" + cancel, d, before ? "URGENT" : "AFTER"));
        }
        return out;
    }

    /** CHK-004 대상: 맞는 포장이 모두 기준일까지 양도양수 종료 또는 취소(모두 취소면 CHK-003으로) */
    static boolean transferEnded(List<StdRow> rows, LocalDate base) {
        return !rows.isEmpty() && !allCancelled(rows)
                && rows.stream().allMatch(r -> r.cancelDate() != null
                        || r.transferEndDate() != null && !r.transferEndDate().isAfter(base));
    }

    /**
     * CHK-004 한 건. bySeq 는 같은 품목기준코드의 표준코드 행들(후속 제품 후보).
     */
    static Finding chk004(Subject s, List<StdRow> rows, List<StdRow> bySeq, LocalDate base) {
        LocalDate end = rows.stream().filter(r -> r.cancelDate() == null)   // 취소 섞인 경우 취소 안 된 포장의 종료일
                .map(StdRow::transferEndDate).max(Comparator.naturalOrder()).orElseThrow();
        List<String> cands = cands(s.candCodes());
        List<String> others = cands.stream().filter(c -> !c.equals(s.code())).toList();
        String flag = s.noticeDate() != null && !end.isBefore(s.noticeDate()) ? "AFTER"
                : !others.isEmpty() ? "SWITCHING" : "URGENT";
        Map<String, Object> d = detail("code", s.code());
        d.put("transferEndDate", end.toString());
        d.put("noticeNo", s.noticeNo());
        d.put("noticeDate", String.valueOf(s.noticeDate()));
        d.put("otherCandidates", others);
        d.put("oldCompany", rows.get(0).company());
        d.putAll(successor(s, rows, bySeq, base, cands, others));
        return new Finding("CHK-004", s.itemId(), "", s.code() + "|" + end, d, flag);
    }

    /**
     * 후속 코드(MDC-015 ③④): 같은 품목기준코드·다른 업체·사용 중(취소·양도양수 종료 아님)인 포장 중
     * 함량 숫자가 병원 규격과 맞고(+1) 입찰 후보 앞 8자리와 맞는(+1) 것을 고른다. 같으면 제품코드가 있는 것, 그다음 표준코드 순.
     * 새 보험코드는 ① 그 제품의 심평원 제품코드 → ② 앞 8자리가 같은 입찰 후보 코드 → ③ 없으면 '확인 필요'(앞 8자리만 보여 줌).
     */
    static Map<String, Object> successor(Subject s, List<StdRow> rows, List<StdRow> bySeq, LocalDate base,
                                         List<String> cands, List<String> others) {
        Set<String> seqs = rows.stream().map(StdRow::itemSeq).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> oldCompanies = rows.stream().map(r -> Objects.toString(r.companyNorm(), "")).collect(Collectors.toSet());
        Set<String> spec = numbers(s.spec());
        List<StdRow> pool = bySeq.stream()
                .filter(r -> seqs.contains(r.itemSeq()))
                .filter(r -> !oldCompanies.contains(Objects.toString(r.companyNorm(), "")))
                .filter(r -> r.cancelDate() == null)
                .filter(r -> r.transferEndDate() == null || r.transferEndDate().isAfter(base))
                .toList();
        Map<String, Object> d = new LinkedHashMap<>();
        if (pool.isEmpty()) {
            d.put("newCodeBasis", "CHECK");
            d.put("basisNote", "같은 품목기준코드에 사용 중인 다른 업체 제품이 없음");
            return d;
        }
        Comparator<StdRow> best = Comparator.<StdRow>comparingInt(r -> score(r, spec, cands))
                .thenComparingInt(r -> r.productCode() == null ? 0 : 1)
                .thenComparing(StdRow::stdCode, Comparator.reverseOrder());
        StdRow pick = pool.stream().max(best).orElseThrow();
        String prefix8 = pick.std9().length() == 9 ? pick.std9().substring(0, 8) : "";
        Map<String, Object> succ = new LinkedHashMap<>();
        succ.put("stdCode", pick.stdCode());
        succ.put("productName", pick.productName());
        succ.put("company", pick.company());
        succ.put("spec", pick.spec());
        succ.put("productCode", pick.productCode());
        succ.put("score", score(pick, spec, cands));
        succ.put("specMatch", !Collections.disjoint(spec, numbers(pick.spec())));
        succ.put("candMatch", cands.stream().anyMatch(c -> c.startsWith(prefix8)));
        d.put("successor", succ);
        d.put("successorCount", pool.size());
        d.put("prefix8", prefix8);
        if (pick.productCode() != null) {
            d.put("newCode", pick.productCode());
            d.put("newCodeBasis", "PRODUCT");
        } else {
            String bid = others.stream().filter(c -> c.startsWith(prefix8)).findFirst().orElse(null);
            d.put("newCode", bid);
            d.put("newCodeBasis", bid != null ? "BID" : "CHECK");
        }
        return d;
    }

    private static int score(StdRow r, Set<String> spec, List<String> cands) {
        String p8 = r.std9().length() == 9 ? r.std9().substring(0, 8) : "~";
        return (Collections.disjoint(spec, numbers(r.spec())) ? 0 : 1) + (cands.stream().anyMatch(c -> c.startsWith(p8)) ? 1 : 0);
    }

    static List<Finding> chk005(List<Subject> subjects) {
        Map<String, List<Subject>> byCode = new TreeMap<>();
        for (Subject s : subjects) {
            if (s.code() != null) {
                byCode.computeIfAbsent(s.code(), k -> new ArrayList<>()).add(s);
            }
        }
        List<Finding> out = new ArrayList<>();
        byCode.forEach((code, members) -> {
            if (members.size() < 2) {
                return;
            }
            List<String> hosp = members.stream().map(Subject::hospCode).sorted().toList();
            String cause = code + "|" + String.join(",", hosp);
            for (Subject s : members) {
                Map<String, Object> d = detail("code", code);
                d.put("members", hosp);
                out.add(new Finding("CHK-005", s.itemId(), code, cause.length() > 500 ? cause.substring(0, 500) : cause, d,
                        null));
            }
        });
        return out;
    }

    static List<Finding> chk006(List<CheckRecords.BidCode> rows) {
        Map<Long, List<CheckRecords.BidCode>> byItem = new LinkedHashMap<>();
        for (CheckRecords.BidCode r : rows) {
            if (r.code() != null) {
                byItem.computeIfAbsent(r.itemId(), k -> new ArrayList<>()).add(r);
            }
        }
        List<Finding> out = new ArrayList<>();
        byItem.forEach((item, list) -> {
            List<String> codes = list.stream().map(CheckRecords.BidCode::code).distinct().toList();
            if (codes.size() < 2) {
                return;
            }
            List<Map<String, Object>> changes = new ArrayList<>();
            String prev = null;
            for (CheckRecords.BidCode r : list) {
                if (!r.code().equals(prev)) {
                    Map<String, Object> c = new LinkedHashMap<>();
                    c.put("noticeNo", r.noticeNo());
                    c.put("postedDate", String.valueOf(r.postedDate()));
                    c.put("code", r.code());
                    changes.add(c);
                    prev = r.code();
                }
            }
            String cause = String.join(" → ", codes);
            Map<String, Object> d = detail("code", list.get(list.size() - 1).code());
            d.put("codes", codes);
            d.put("changes", changes);
            out.add(new Finding("CHK-006", item, "", cause.length() > 500 ? cause.substring(0, 500) : cause, d, null));
        });
        return out;
    }

    /** 특수관리 구분이 마약인가(한외마약은 아님) */
    static boolean narcotic(String specialClass) {
        return specialClass != null && specialClass.contains("마약") && !specialClass.contains("한외");
    }

    static List<Finding> chk010(List<Subject> subjects, Map<Long, List<StdRow>> linked) {
        List<Finding> out = new ArrayList<>();
        for (Subject s : subjects) {
            List<StdRow> rows = linked.get(s.itemId());
            if (rows == null) {
                continue;
            }
            boolean official = rows.stream().anyMatch(r -> narcotic(r.specialClass()));
            String other = rows.stream().map(StdRow::specialClass).filter(c -> c != null && !c.isBlank())
                    .findFirst().orElse(null);
            boolean hosp = s.bidGroup() != null && s.bidGroup().contains("마약");
            String flag;
            String note;
            if (official && !hosp) {
                flag = null;
                note = "심평원은 마약인데 병원 입찰그룹에 마약 표시가 없음";
            } else if (hosp && !official && other != null) {
                flag = "INFO";
                note = "병원은 마약 그룹인데 심평원 특수관리 구분은 '" + other + "'";
            } else {
                continue;
            }
            String sc = official ? rows.stream().map(StdRow::specialClass).filter(CheckRules::narcotic).findFirst().orElse("마약")
                    : other;
            Map<String, Object> d = detail("code", s.code());
            d.put("specialClass", sc);
            d.put("bidGroup", s.bidGroup());
            d.put("note", note);
            d.put("productName", rows.get(0).productName());
            out.add(new Finding("CHK-010", s.itemId(), "", s.code() + "|" + sc + "|" + Objects.toString(s.bidGroup(), ""), d,
                    flag));
        }
        return out;
    }

    /**
     * CHK-012: 병원 규격과 공식 규격·제품명의 함량이 단위를 맞춰도 하나도 겹치지 않음. 무게(mg), 부피(ml), 역가(IU),
     * 농도(mg/ml·IU/ml)로 바꿔 비교하고, 양쪽에 같은 종류의 값이 없으면(예: 병원은 농도, 공식은 포장 부피) 판단하지 않는다.
     */
    static List<Finding> chk012(List<Subject> subjects, Map<Long, List<StdRow>> linked) {
        List<Finding> out = new ArrayList<>();
        for (Subject s : subjects) {
            List<StdRow> rows = linked.get(s.itemId());
            Map<String, Set<Double>> hosp = amounts(s.spec());
            if (rows == null || hosp.isEmpty()) {
                continue;
            }
            Map<String, Set<Double>> official = new TreeMap<>();
            for (StdRow r : rows) {
                amounts(r.spec()).forEach((k, v) -> official.computeIfAbsent(k, x -> new HashSet<>()).addAll(v));
                amounts(r.productName()).forEach((k, v) -> official.computeIfAbsent(k, x -> new HashSet<>()).addAll(v));
            }
            addTotals(official);
            Set<String> shared = new HashSet<>(hosp.keySet());
            shared.retainAll(official.keySet());
            if (shared.isEmpty() || shared.stream().anyMatch(k -> overlaps(hosp.get(k), official.get(k)))) {
                continue;
            }
            Map<String, Object> d = detail("code", s.code());
            d.put("hospSpec", s.spec());
            d.put("officialSpec", rows.get(0).spec());
            d.put("productName", rows.get(0).productName());
            d.put("compared", String.join(",", new TreeSet<>(shared)));
            String cause = s.code() + "|" + s.spec();
            out.add(new Finding("CHK-012", s.itemId(), "", cause.length() > 500 ? cause.substring(0, 500) : cause, d, null));
        }
        return out;
    }

    private static final String MASS = "마이크로그램|마이크로그람|밀리그램|밀리그람|그램|그람|mcg|μg|µg|㎍|ug|mg|㎎|g";
    private static final String VOLUME = "밀리리터|리터|ml|㎖|ℓ|l";
    private static final String UNITS = "iu|units?|단위";
    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\d.])(\\d+(?:\\.\\d+)?)\\s*(" + MASS + "|" + VOLUME + "|" + UNITS + ")(?![a-z])", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONC = Pattern.compile(
            "(?<![\\d.])(\\d+(?:\\.\\d+)?)\\s*(" + MASS + "|" + UNITS + ")\\s*/\\s*(\\d+(?:\\.\\d+)?)?\\s*(" + VOLUME
                    + ")(?![a-z])", Pattern.CASE_INSENSITIVE);
    private static final Pattern COMBO = Pattern.compile(
            "(?<![\\d.])(\\d+(?:\\.\\d+)?)/(?=(\\d+(?:\\.\\d+)?)\\s*(" + MASS + ")(?![a-z]))", Pattern.CASE_INSENSITIVE);

    /**
     * 글에서 함량을 꺼내 종류별(mg, ml, iu, mg/ml, iu/ml)로 같은 단위로 바꾼다. 쉼표는 지운다(1,000mg = 1000mg).
     * '/' 뒤의 부피(6MG/1ML 의 1ML)는 농도의 분모라 부피로 세지 않는다.
     */
    static Map<String, Set<Double>> amounts(String text) {
        Map<String, Set<Double>> out = new TreeMap<>();
        if (text == null) {
            return out;
        }
        String t = text.replace(",", "");
        // 복합제 "250/100MG" 는 앞 숫자에도 같은 단위를 붙인다 → "250MG/100MG"
        for (String before = null; !t.equals(before); ) {
            before = t;
            t = COMBO.matcher(t).replaceAll("$1$3/");
        }
        Matcher m = AMOUNT.matcher(t);
        while (m.find()) {
            String u = m.group(2).toLowerCase();
            String kind = kind(u);
            if (kind.equals("ml") && t.substring(0, m.start()).stripTrailing().endsWith("/")) {
                continue;
            }
            out.computeIfAbsent(kind, k -> new HashSet<>()).add(Double.parseDouble(m.group(1)) * scale(u));
        }
        Matcher c = CONC.matcher(t);
        while (c.find()) {
            String u = c.group(2).toLowerCase();
            double amount = Double.parseDouble(c.group(1)) * scale(u);
            double vol = (c.group(3) == null ? 1 : Double.parseDouble(c.group(3))) * scale(c.group(4).toLowerCase());
            if (vol > 0) {
                out.computeIfAbsent(kind(u) + "/ml", k -> new HashSet<>()).add(amount / vol);
            }
        }
        return out;
    }

    /** 공식 쪽은 제품명의 농도 × 규격의 부피도 함량으로 본다(50mg/mL 제품의 0.3밀리리터 = 15mg) */
    private static void addTotals(Map<String, Set<Double>> official) {
        Set<Double> vols = official.getOrDefault("ml", Set.of());
        for (String kind : List.of("mg", "iu")) {
            Set<Double> conc = official.getOrDefault(kind + "/ml", Set.of());
            Set<Double> totals = new HashSet<>();
            conc.forEach(cv -> vols.forEach(v -> totals.add(cv * v)));
            if (!totals.isEmpty()) {
                official.computeIfAbsent(kind, k -> new HashSet<>()).addAll(totals);
            }
        }
    }

    private static String kind(String unit) {
        if (unit.matches(MASS.toLowerCase())) {
            return "mg";
        }
        return unit.matches(VOLUME.toLowerCase()) ? "ml" : "iu";
    }

    private static double scale(String unit) {
        return switch (unit) {
            case "마이크로그램", "마이크로그람", "mcg", "μg", "µg", "㎍", "ug" -> 0.001;
            case "그램", "그람", "g", "리터", "l", "ℓ" -> 1000;
            default -> 1;
        };
    }

    private static boolean overlaps(Set<Double> a, Set<Double> b) {
        for (double x : a) {
            for (double y : b) {
                if (Math.abs(x - y) <= 1e-6 * Math.max(Math.abs(x), Math.abs(y))) {
                    return true;
                }
            }
        }
        return false;
    }

    static List<String> cands(String candCodes) {
        if (candCodes == null || candCodes.isBlank()) {
            return List.of();
        }
        return Arrays.stream(candCodes.split(",")).map(String::strip).filter(c -> !c.isEmpty()).toList();
    }

    static Set<String> numbers(String text) {
        Set<String> out = new HashSet<>();
        if (text != null) {
            Matcher m = NUM.matcher(text.replace(",", ""));
            while (m.find()) {
                out.add(m.group());
            }
        }
        return out;
    }

    private static Map<String, Object> detail(String key, Object value) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put(key, value);
        return d;
    }
}

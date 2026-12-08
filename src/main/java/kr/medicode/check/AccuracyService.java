package kr.medicode.check;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.check.CheckRecords.BidCode;
import kr.medicode.check.CheckRecords.Finding;
import kr.medicode.check.CheckRecords.StdRow;
import kr.medicode.check.CheckRecords.Subject;
import kr.medicode.check.CheckRecords.Version;

/**
 * 점검 정확도 측정(MDC-025). 김형준 버전 AccuracyService·DemoScenarios 방식을 옮겼다.
 * 정답을 심어 둔 가상 품목(원내코드 ZDEMO-xx)을 현재 판의 실제 코드로 만들어 점검 판정({@link CheckService#evaluate})에 넣고,
 * 규칙별 정탐(TP)·오탐(FP)·미탐(FN)·정상(TN)을 센다. 메모리에서만 계산하므로 DB의 품목·점검 결과는 바뀌지 않는다.
 * 식약처 규칙(EXT-001·002)은 바깥 API 대조라 가상 품목으로 재현할 수 없어 뺀다.
 */
@Service
@Transactional(readOnly = true)
public class AccuracyService {

    static final String PREFIX = "ZDEMO-";
    /** 심평원에 없을 9자리 코드 후보(CHK-002). 실제로 없는지 만들 때 확인한다 */
    static final List<String> ABSENT = List.of("999990011", "999990022", "999990033", "999990044");

    /** 정답이 있는 가상 품목 하나. expected 가 비면 어떤 규칙에도 걸리면 안 된다 */
    public record Scenario(String code, String title, Set<String> expected) {
    }

    public record ItemResult(Scenario scenario, Set<String> detected, Set<String> missed, Set<String> extra) {

        public boolean ok() {
            return missed.isEmpty() && extra.isEmpty();
        }
    }

    public record RuleResult(String ruleId, int tp, int fp, int fn, int tn) {

        public String precision() {
            return tp + fp == 0 ? "-" : Math.round(tp * 100.0 / (tp + fp)) + "%";
        }

        public String recall() {
            return tp + fn == 0 ? "-" : Math.round(tp * 100.0 / (tp + fn)) + "%";
        }
    }

    public record Report(Version version, LocalDateTime measuredAt, List<RuleResult> rules, List<ItemResult> items,
                         List<String> skipped) {

        public long okItems() {
            return items.stream().filter(ItemResult::ok).count();
        }

        public int tp() {
            return rules.stream().mapToInt(RuleResult::tp).sum();
        }

        public int fp() {
            return rules.stream().mapToInt(RuleResult::fp).sum();
        }

        public int fn() {
            return rules.stream().mapToInt(RuleResult::fn).sum();
        }
    }

    private final CheckService check;
    private final CheckMapper checkMapper;
    private final AccuracyMapper mapper;

    public AccuracyService(CheckService check, CheckMapper checkMapper, AccuracyMapper mapper) {
        this.check = check;
        this.checkMapper = checkMapper;
        this.mapper = mapper;
    }

    /** 현재 판이 없으면 빈 값 */
    public Optional<Report> measure() {
        Optional<Version> found = checkMapper.findVersion(null);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Version v = found.get();
        Builder b = new Builder(v);
        List<AccuracyMapper.Pick> normal = b.picks("NORMAL", 7);
        List<AccuracyMapper.Pick> narc = b.picks("NARCOTIC", 2);
        List<AccuracyMapper.Pick> hanoe = b.picks("HANOE", 1);
        List<AccuracyMapper.Pick> hyang = b.picks("HYANG", 1);
        List<AccuracyMapper.Pick> cancel = b.picks("CANCELLED", 1);
        List<AccuracyMapper.Pick> transfer = b.picks("TRANSFERRED", 1);
        List<String> absent = ABSENT.stream().filter(c -> mapper.used(v.versionId(), c) == 0).limit(2).toList();

        if (normal.size() >= 7) {
            b.add("정상 연결(제품코드, 규격 같음)", Set.of(), normal.get(0), normal.get(0).code(), "일반약", null);
            b.add("CHK-001 · 보험코드 대신 '원료'", Set.of("CHK-001"), normal.get(1), "원료", "일반약", null);
            b.add("CHK-001 · 엑셀에서 앞자리 0이 빠진 8자리", Set.of("CHK-001"), normal.get(1), stripLeading(normal.get(1).code()),
                    "일반약", null);
            b.add("CHK-005 · 같은 보험코드를 쓰는 원내코드 ①", Set.of("CHK-005"), normal.get(2), normal.get(2).code(), "일반약", null);
            b.add("CHK-005 · 같은 보험코드를 쓰는 원내코드 ②", Set.of("CHK-005"), normal.get(2), normal.get(2).code(), "일반약", null);
            b.add("CHK-012 · 병원 규격 숫자가 공식 규격과 다름", Set.of("CHK-012"), normal.get(3), normal.get(3).code(),
                    "일반약", "999밀리그램");
            b.add("CHK-006 · 공고마다 다른 보험코드", Set.of("CHK-006"), normal.get(4), normal.get(4).code(), "일반약", null,
                    normal.get(5).code(), normal.get(4).code());
            b.add("CHK-006 정상 · 공고가 두 번이어도 같은 보험코드", Set.of(), normal.get(6), normal.get(6).code(), "일반약", null,
                    normal.get(6).code(), normal.get(6).code());
        } else {
            b.skipped.add("사용 중인 일반 제품이 모자라 정상·CHK-001·005·006·012 시나리오를 만들지 못함");
        }
        for (int i = 0; i < absent.size(); i++) {
            b.add("CHK-002 · 심평원에 없는 9자리 코드" + (i == 0 ? "" : " (2)"), Set.of("CHK-002"), null, absent.get(i), "일반약", null);
        }
        if (narc.size() >= 2) {
            b.add("CHK-010 · 심평원 마약인데 입찰그룹에 마약 표시 없음", Set.of("CHK-010"), narc.get(0), narc.get(0).code(), "일반약", null);
            b.add("CHK-010 정상 · 심평원 마약 + 마약 입찰그룹", Set.of(), narc.get(1), narc.get(1).code(), "마약", null);
        } else {
            b.skipped.add("현재 판에 마약 제품이 모자람");
        }
        if (!hanoe.isEmpty()) {
            b.add("CHK-010 정상 · 한외마약은 마약 표시 대상 아님", Set.of(), hanoe.get(0), hanoe.get(0).code(), "일반약", null);
        }
        if (!hyang.isEmpty()) {
            b.add("CHK-010 · 마약 입찰그룹인데 심평원은 향정", Set.of("CHK-010"), hyang.get(0), hyang.get(0).code(), "마약", null);
        }
        if (!cancel.isEmpty()) {
            b.add("CHK-003 · 모든 포장이 허가 취소된 코드", Set.of("CHK-003"), cancel.get(0), cancel.get(0).code(), "일반약", null);
        }
        if (!transfer.isEmpty()) {
            b.add("CHK-004 · 양도양수로 사용이 끝난 옛 업체 코드", Set.of("CHK-004"), transfer.get(0), transfer.get(0).code(), "일반약",
                    null);
        }

        List<Finding> findings = check.evaluate(v, b.subjects, b.rows(), b.bidCodes);
        Map<Long, Set<String>> detected = new HashMap<>();
        findings.forEach(f -> detected.computeIfAbsent(f.itemId(), k -> new TreeSet<>()).add(f.ruleId()));

        List<ItemResult> items = new ArrayList<>();
        for (int i = 0; i < b.scenarios.size(); i++) {
            Scenario s = b.scenarios.get(i);
            Set<String> d = detected.getOrDefault(b.subjects.get(i).itemId(), new TreeSet<>());
            Set<String> missed = new TreeSet<>(s.expected());
            missed.removeAll(d);
            Set<String> extra = new TreeSet<>(d);
            extra.removeAll(s.expected());
            items.add(new ItemResult(s, d, missed, extra));
        }
        List<RuleResult> rules = new ArrayList<>();
        for (String rule : CheckRules.RULES) {
            int tp = 0, fp = 0, fn = 0, tn = 0;
            for (ItemResult i : items) {
                boolean exp = i.scenario().expected().contains(rule);
                boolean got = i.detected().contains(rule);
                if (exp && got) {
                    tp++;
                } else if (got) {
                    fp++;
                } else if (exp) {
                    fn++;
                } else {
                    tn++;
                }
            }
            rules.add(new RuleResult(rule, tp, fp, fn, tn));
        }
        return Optional.of(new Report(v, LocalDateTime.now(), rules, items, b.skipped));
    }

    /** 가상 품목·공고 행을 만든다. 품목 번호는 DB 번호와 겹치지 않게 음수 */
    private final class Builder {
        final Version v;
        final List<Scenario> scenarios = new ArrayList<>();
        final List<Subject> subjects = new ArrayList<>();
        final List<BidCode> bidCodes = new ArrayList<>();
        final List<String> skipped = new ArrayList<>();

        Builder(Version v) {
            this.v = v;
        }

        List<AccuracyMapper.Pick> picks(String kind, int n) {
            return mapper.picks(v.versionId(), v.baseDate(), kind, n);
        }

        Scenario add(String title, Set<String> expected, AccuracyMapper.Pick p, String raw, String group, String spec,
                     String... notices) {
            int no = scenarios.size() + 1;
            long id = -no;
            String hosp = PREFIX + String.format("%02d", no);
            String code = raw != null && raw.matches("\\d{9}") ? raw : null;
            String sp = spec != null ? spec : (p == null ? "10밀리그램" : p.spec());
            Scenario s = new Scenario(hosp, title, expected);
            scenarios.add(s);
            subjects.add(new Subject(id, hosp, code, sp, v.baseDate(), "ZDEMO", raw, null, group));
            for (int i = 0; i < notices.length; i++) {
                bidCodes.add(new BidCode(id, "ZDEMO" + i, v.baseDate().minusDays(notices.length - i), notices[i]));
            }
            return s;
        }

        /** 가상 품목의 코드에 맞는 표준코드 행(점검 엔진과 같은 P/R/S 자리) */
        List<StdRow> rows() {
            Set<String> codes = new LinkedHashSet<>();
            subjects.forEach(s -> {
                if (s.code() != null) {
                    codes.add(s.code());
                }
            });
            if (codes.isEmpty()) {
                return List.of();
            }
            Map<String, List<AccuracyMapper.CodeRow>> byCode = new HashMap<>();
            mapper.rows(v.versionId(), codes).forEach(r -> byCode.computeIfAbsent(r.code(), k -> new ArrayList<>()).add(r));
            List<StdRow> out = new ArrayList<>();
            for (Subject s : subjects) {
                for (AccuracyMapper.CodeRow r : byCode.getOrDefault(s.code(), List.of())) {
                    out.add(new StdRow(s.itemId(), r.via(), r.stdCode(), r.repCode(), r.productCode(), r.itemSeq(), r.company(),
                            r.companyNorm(), r.productName(), r.spec(), r.cancelDate(), r.transferEndDate(), r.specialClass()));
                }
            }
            return out;
        }
    }

    private static String stripLeading(String code) {
        String s = code.replaceFirst("^0+", "");
        return s.length() == code.length() ? code.substring(1) : s;
    }
}

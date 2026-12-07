package com.medicode.demo;

import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.BidRow;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.check.CheckEngine;
import com.medicode.check.CheckModels;
import com.medicode.common.BusinessException;
import com.medicode.demo.DemoScenarios.Scenario;
import com.medicode.stdcode.StdMapper;
import com.medicode.stdcode.StdModels.StdVersion;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

/**
 * 점검 정확도 측정 (MDC-025).
 * 정답을 심어 둔 가상 품목만 실제 점검 엔진(CheckEngine)에 넣고, 결과를 정답과 비교해 규칙별 정탐·오탐·미탐을 센다.
 * 메모리에서만 계산하므로 DB의 병원 품목·점검 결과는 바뀌지 않는다.
 */
@Service
public class AccuracyService {

    /** 측정에서 빼는 규칙: 외부 API 대조라 가상 품목으로 재현할 수 없다. */
    public static final Set<String> EXCLUDED = Set.of("MFDS");

    private final DemoScenarios scenarios;
    private final CheckEngine engine;
    private final StdMapper std;
    private final BidMapper bids;

    public AccuracyService(DemoScenarios scenarios, CheckEngine engine, StdMapper std, BidMapper bids) {
        this.scenarios = scenarios;
        this.engine = engine;
        this.std = std;
        this.bids = bids;
    }

    /** 품목 하나의 판정. */
    public record ItemResult(Scenario scenario, Set<String> detected, Set<String> tp, Set<String> fp, Set<String> fn) {
        public boolean ok() {
            return fp.isEmpty() && fn.isEmpty();
        }
    }

    /** 규칙 하나의 집계. tn: 정답도 없고 걸리지도 않음. */
    public record RuleResult(CheckModels.Rule rule, int tp, int fp, int fn, int tn, boolean excluded) {
        public String precision() {
            return tp + fp == 0 ? "-" : String.format("%.0f%%", tp * 100.0 / (tp + fp));
        }

        public String recall() {
            return tp + fn == 0 ? "-" : String.format("%.0f%%", tp * 100.0 / (tp + fn));
        }
    }

    public record Report(StdVersion version, LocalDateTime measuredAt, List<RuleResult> rules, List<ItemResult> items,
                        int tp, int fp, int fn) {
        public long okItems() {
            return items.stream().filter(ItemResult::ok).count();
        }
    }

    public Report measure() {
        StdVersion v = std.current();
        if (v == null) {
            throw new BusinessException("심평원 표준코드가 적재되지 않아 측정할 수 없습니다.");
        }
        Integer year = bids.latestYear();
        List<Scenario> list = scenarios.build(v.versionId, year == null ? v.baseDate.getYear() : year);
        List<HospItem> items = list.stream().map(Scenario::item).toList();
        List<BidRow> rows = list.stream().flatMap(s -> s.rows().stream()).toList();
        CheckEngine.Result res = engine.compute(v.versionId, items, Map.of(), rows, Map.of());

        Map<String, Set<String>> detected = new HashMap<>();
        res.findings().values().forEach(f -> detected.computeIfAbsent(f.hospCode(), k -> new TreeSet<>()).add(f.ruleId()));

        List<ItemResult> out = new ArrayList<>();
        for (Scenario s : list) {
            Set<String> d = detected.getOrDefault(s.code(), new TreeSet<>());
            Set<String> tp = new TreeSet<>(s.expected());
            tp.retainAll(d);
            Set<String> fp = new TreeSet<>(d);
            fp.removeAll(s.expected());
            Set<String> fn = new TreeSet<>(s.expected());
            fn.removeAll(d);
            out.add(new ItemResult(s, d, tp, fp, fn));
        }

        List<RuleResult> rules = new ArrayList<>();
        int tpSum = 0;
        int fpSum = 0;
        int fnSum = 0;
        for (CheckModels.Rule r : CheckModels.RULES) {
            if (EXCLUDED.contains(r.id())) {
                rules.add(new RuleResult(r, 0, 0, 0, 0, true));
                continue;
            }
            int tp = 0;
            int fp = 0;
            int fn = 0;
            int tn = 0;
            for (ItemResult i : out) {
                boolean exp = i.scenario().expected().contains(r.id());
                boolean got = i.detected().contains(r.id());
                if (exp && got) {
                    tp++;
                } else if (!exp && got) {
                    fp++;
                } else if (exp) {
                    fn++;
                } else {
                    tn++;
                }
            }
            tpSum += tp;
            fpSum += fp;
            fnSum += fn;
            rules.add(new RuleResult(r, tp, fp, fn, tn, false));
        }
        return new Report(v, LocalDateTime.now(), rules, out, tpSum, fpSum, fnSum);
    }
}

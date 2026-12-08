package kr.medicode.external;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import kr.medicode.check.CheckRecords.Finding;
import kr.medicode.stdcode.CompanyNames;

/**
 * 식약처 공지를 원내 품목과 맞춘다(MDC-027 ②). 판정만 하고 DB는 건드리지 않는다.
 * <ul>
 *   <li>공급중단(EXT-001): ① 품목기준코드 → ② 표준코드·보험코드 → ③ 제품명 + 업체명</li>
 *   <li>회수·판매중지(EXT-002): ① 표준코드 → ② 품목기준코드</li>
 * </ul>
 * 앞 단계에서 하나라도 맞으면 뒤 단계는 보지 않는다. 원내 품목 쪽 값은 지금 쓰는 보험코드와, 그 코드에 맞는 현재 판 표준코드 행
 * (제품코드·대표코드 가운데·포장코드 가운데로 맞은 행)의 표준코드·품목기준코드·제품명·업체명, 지금 연결의 품목기준코드다.
 * 13자리 표준코드는 원내 표준코드와 같거나, 4~12번째 자리(보험코드 자리)가 원내 보험코드와 같으면 맞다고 본다.
 * <p>
 * 품목 하나에 규칙마다 검토 대상 한 건. 원인 값은 걸린 공지 번호들이라 새 공지가 더 걸리면 재발(REOPEN)로 다시 미처리가 된다.
 * 가장 최근 공지일이 대조한 날 기준 1년 안이면 우선 검토(URGENT), 그보다 오래됐으면 참고(INFO).
 */
public final class MfdsMatcher {

    public static final String SUPPLY_RULE = "EXT-001";
    public static final String RECALL_RULE = "EXT-002";
    public static final List<String> RULES = List.of(SUPPLY_RULE, RECALL_RULE);

    static final String BY_SEQ = "SEQ";
    static final String BY_CODE = "CODE";
    static final String BY_NAME = "NAME";

    private static final int CAUSE_MAX = 500;
    private static final int REASON_SHOWN = 200;

    private MfdsMatcher() {
    }

    /** DB에 저장된 공지(번호 + 읽은 값) */
    public record Stored(long noticeId, MfdsNotice notice) {
    }

    /** 원내 품목 쪽 한 행. 표준코드 행이 없으면 stdCode·productName·company 는 null */
    public record Target(Long itemId, String hospCode, String code, String stdCode, String itemSeq, String productName,
                         String company) {
    }

    record Hit(Stored stored, String basis) {
    }

    public static List<Finding> match(List<Stored> notices, List<Target> targets, LocalDate today) {
        Index idx = new Index(targets);
        Map<String, Map<Long, List<Hit>>> byRule = new TreeMap<>();
        for (Stored s : notices) {
            MfdsNotice n = s.notice();
            boolean supply = MfdsNotice.SUPPLY.equals(n.source());
            Map<Long, String> items = supply ? idx.supply(n) : idx.recall(n);
            Map<Long, List<Hit>> rule = byRule.computeIfAbsent(supply ? SUPPLY_RULE : RECALL_RULE, k -> new TreeMap<>());
            items.forEach((itemId, basis) -> rule.computeIfAbsent(itemId, k -> new ArrayList<>()).add(new Hit(s, basis)));
        }
        List<Finding> out = new ArrayList<>();
        byRule.forEach((rule, items) -> items.forEach((itemId, hits) -> out.add(finding(rule, itemId, hits,
                idx.codeOf.get(itemId), today))));
        return out;
    }

    static Finding finding(String rule, long itemId, List<Hit> hits, String code, LocalDate today) {
        List<Hit> sorted = new ArrayList<>(hits);
        sorted.sort(Comparator.comparing((Hit h) -> h.stored().notice().reportDate(),
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(h -> -h.stored().noticeId()));
        Hit latest = sorted.get(0);
        LocalDate latestDate = latest.stored().notice().reportDate();
        String flag = latestDate != null && !latestDate.isBefore(today.minusYears(1)) ? "URGENT" : "INFO";

        String ids = sorted.stream().map(h -> h.stored().noticeId()).sorted().map(String::valueOf)
                .collect(Collectors.joining(","));
        String cause = ids.length() <= CAUSE_MAX ? ids : sorted.size() + "건:" + MfdsNotice.sha1(ids);

        List<Map<String, Object>> list = new ArrayList<>();
        for (Hit h : sorted) {
            MfdsNotice n = h.stored().notice();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("noticeId", h.stored().noticeId());
            m.put("kind", n.kindLabel());
            m.put("date", n.reportDate() == null ? null : n.reportDate().toString());
            m.put("productName", n.productName());
            m.put("company", n.company());
            m.put("reason", MfdsNotice.cut(n.reason(), REASON_SHOWN));
            m.put("itemSeq", n.itemSeq());
            m.put("basis", h.basis());
            list.add(m);
        }
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("code", code);
        d.put("count", sorted.size());
        d.put("latestDate", latestDate == null ? null : latestDate.toString());
        d.put("notices", list);
        return new Finding(rule, itemId, "", cause, d, flag, latest.stored().noticeId());
    }

    /** 제품명 비교용: 공백을 지우고 영문은 소문자 */
    static String nameKey(String s) {
        if (s == null) {
            return null;
        }
        String n = s.replaceAll("\\s", "").toLowerCase(Locale.ROOT);
        return n.isEmpty() ? null : n;
    }

    /** 원내 품목 쪽 찾아보기 표 */
    static final class Index {
        final Map<String, Set<Long>> bySeq = new HashMap<>();
        final Map<String, Set<Long>> byStd = new HashMap<>();
        final Map<String, Set<Long>> byCode = new HashMap<>();
        final Map<String, List<Target>> byName = new HashMap<>();
        final Map<Long, String> codeOf = new HashMap<>();

        Index(List<Target> targets) {
            for (Target t : targets) {
                long id = t.itemId();
                if (t.code() != null) {
                    codeOf.putIfAbsent(id, t.code());
                    byCode.computeIfAbsent(t.code(), k -> new LinkedHashSet<>()).add(id);
                }
                if (t.itemSeq() != null) {
                    bySeq.computeIfAbsent(t.itemSeq(), k -> new LinkedHashSet<>()).add(id);
                }
                if (t.stdCode() != null) {
                    byStd.computeIfAbsent(t.stdCode(), k -> new LinkedHashSet<>()).add(id);
                }
                String nk = nameKey(t.productName());
                if (nk != null && t.company() != null) {
                    byName.computeIfAbsent(nk, k -> new ArrayList<>()).add(t);
                }
            }
        }

        Map<Long, String> supply(MfdsNotice n) {
            Map<Long, String> hit = bySeq(n);
            if (hit.isEmpty()) {
                hit = byCodes(n);
            }
            if (hit.isEmpty()) {
                hit = byName(n);
            }
            return hit;
        }

        Map<Long, String> recall(MfdsNotice n) {
            Map<Long, String> hit = byCodes(n);
            return hit.isEmpty() ? bySeq(n) : hit;
        }

        Map<Long, String> bySeq(MfdsNotice n) {
            Map<Long, String> out = new TreeMap<>();
            if (n.itemSeq() != null) {
                bySeq.getOrDefault(n.itemSeq(), Set.of()).forEach(id -> out.put(id, BY_SEQ));
            }
            return out;
        }

        Map<Long, String> byCodes(MfdsNotice n) {
            Map<Long, String> out = new TreeMap<>();
            for (String c : n.codes()) {
                if (c.length() == 13) {
                    byStd.getOrDefault(c, Set.of()).forEach(id -> out.put(id, BY_CODE));
                    byCode.getOrDefault(c.substring(3, 12), Set.of()).forEach(id -> out.put(id, BY_CODE));
                } else {
                    byCode.getOrDefault(c, Set.of()).forEach(id -> out.put(id, BY_CODE));
                }
            }
            return out;
        }

        Map<Long, String> byName(MfdsNotice n) {
            Map<Long, String> out = new TreeMap<>();
            String nk = nameKey(n.productName());
            if (nk == null || n.company() == null) {
                return out;
            }
            for (Target t : byName.getOrDefault(nk, List.of())) {
                if (CompanyNames.same(t.company(), n.company())) {
                    out.put(t.itemId(), BY_NAME);
                }
            }
            return out;
        }
    }
}

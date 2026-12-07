package com.medicode.check;

import com.medicode.bid.BidModels.BidRow;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.check.CheckModels.ItemLink;
import com.medicode.common.Texts;
import com.medicode.stdcode.StdMapper;
import com.medicode.stdcode.StdModels.StdRow;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import org.springframework.stereotype.Component;

/**
 * 연결·점검 계산. 2026-12-01에 일산병원 데이터로 검증한 분석 규칙과 같은 방식으로 계산한다.
 * <ol>
 *   <li>보험코드 연결 (MDC-010 v1.1.0): ① 제품코드 → ②-1 대표코드 4~12번째 자리 → ②-2 포장 표준코드 4~12번째 자리(업체명이 같을 때만,
 *       다르거나 비교할 수 없으면 '확인 필요') → ③ 연결 없음. 업체명은 팀 이슈 I-19 규칙({@link Texts#sameCompany})</li>
 *   <li>허가 취소: 맞는 모든 포장에 취소일자 ('확인 필요' 품목도 그 포장으로 점검 = 정답표 7건)</li>
 *   <li>양도양수 종료: 맞는 모든 포장에 실제 종료일 (9999로 시작하면 종료 아님, 모두 취소면 허가 취소로만 = 정답표 31건).
 *       공고 후 종료 → 공고 후, 공고 전 종료 + 입찰 후보에 다른 코드 → 전환 중, 없으면 우선 검토</li>
 *   <li>후속 코드: 같은 품목기준코드 · 다른 업체 · 사용 중 제품 중 함량·입찰 후보가 맞는 제품.
 *       보험코드는 ① 심평원 제품코드 → ② 앞 8자리가 같은 입찰 후보 → ③ 확인 필요</li>
 * </ol>
 */
@Component
public class CheckEngine {

    private static final int CHUNK = 1500;
    private final StdMapper std;

    public CheckEngine(StdMapper std) {
        this.std = std;
    }

    /** 규칙 하나에 걸린 품목. */
    public record Finding(String ruleId, String hospCode, String groupKey, String cause, String priority) {
        public String key() {
            return ruleId + ":" + hospCode;
        }
    }

    public record Result(List<ItemLink> links, Map<String, Finding> findings) {
    }

    public Result compute(long versionId, List<HospItem> items, Map<String, String> overrides, List<BidRow> yearRows,
                          Map<String, List<String>> mfdsMatches) {
        Map<String, String> cur = new LinkedHashMap<>();
        for (HospItem h : items) {
            cur.put(h.hospCode, Texts.clean(overrides.getOrDefault(h.hospCode, h.stdCol)));
        }
        Set<String> codes9 = new HashSet<>();
        cur.values().forEach(c -> {
            if (Texts.isCode9(c)) {
                codes9.add(c);
            }
        });
        Map<String, List<StdRow>> byProduct = group(fetch(versionId, codes9, std::findByProductCodes), r -> r.productCode);
        Set<String> rest = new HashSet<>(codes9);
        rest.removeAll(byProduct.keySet());
        Map<String, List<StdRow>> byRep9 = group(fetch(versionId, rest, std::findByRep9), r -> r.rep9);
        rest.removeAll(byRep9.keySet());
        Map<String, List<StdRow>> byStd9 = group(fetch(versionId, rest, std::findByStd9), r -> r.std9);

        // 1단계: 연결
        Map<String, List<StdRow>> linkedRows = new HashMap<>();
        List<ItemLink> links = new ArrayList<>();
        Map<String, ItemLink> linkOf = new HashMap<>();
        Set<String> endedItemCodes = new HashSet<>();
        for (HospItem h : items) {
            String c = cur.get(h.hospCode);
            ItemLink l = new ItemLink();
            l.hospCode = h.hospCode;
            l.versionId = versionId;
            l.curCode = c;
            l.codeFormat = Texts.isCode9(c) ? "9자리" : "기타";
            List<StdRow> rows = List.of();
            boolean confirmed = true;   // 확인 필요(업체명 다름·비교 불가)면 false: 연결은 아니고 점검에만 쓴다
            l.linkType = "없음";
            l.linkNote = Texts.isCode9(c) ? "심평원 제품코드·대표코드·포장 표준코드 어디에도 없음" : "9자리 숫자가 아님";
            if (Texts.isCode9(c)) {
                if (byProduct.containsKey(c)) {                       // ① 제품코드(개정후)
                    rows = byProduct.get(c);
                    l.linkType = "제품코드";
                    l.linkNote = "보험코드 = 심평원 제품코드";
                } else if (byRep9.containsKey(c)) {                  // ②-1 대표코드 4~12번째 자리
                    rows = byRep9.get(c);
                    l.linkType = "대표코드";
                    l.linkNote = "보험코드 = 대표코드 4~12번째 자리";
                } else if (byStd9.containsKey(c)) {                  // ②-2 포장 표준코드: 업체명이 같을 때만
                    List<StdRow> pack = byStd9.get(c);
                    String hosp = h.hospCompany(c);
                    // 같은 9자리에 맞는 포장들의 업체명 중 하나라도 같으면 일치 (I-19)
                    String official = pack.stream().map(r -> r.company).filter(x -> x != null && !Texts.companyKey(x).isEmpty())
                        .filter(x -> Texts.sameCompany(hosp, x)).findFirst()
                        .orElse(pack.stream().map(r -> r.company).filter(x -> x != null && !x.isBlank()).findFirst().orElse(null));
                    rows = pack;   // 확인 필요여도 취소·양도양수 점검은 이 포장들로 한다 (정답표 CHK-003 7 · CHK-004 31)
                    if (overrides.containsKey(h.hospCode)) {
                        l.linkType = "포장코드(승인)";
                        l.linkNote = "승인된 연결 · 포장 표준코드 4~12번째 자리";
                    } else if (Texts.sameCompany(hosp, official)) {
                        l.linkType = "포장코드(업체명 일치)";
                        l.linkNote = "포장 표준코드 4~12번째 자리 · 업체명 일치 (" + official + ")";
                    } else {
                        confirmed = false;
                        l.linkType = "확인 필요";
                        l.linkNote = Texts.companyKey(hosp).isEmpty() || official == null
                            ? "포장 표준코드로만 맞음 · 병원 업체명이 없어 비교할 수 없음 (심평원: " + official + ")"
                            : "포장 표준코드로만 맞음 · 업체명 다름 (병원: " + hosp + " / 심평원: " + official + ")";
                    }
                }
            }
            linkedRows.put(h.hospCode, rows);
            if (!rows.isEmpty()) {
                StdRow first = rows.get(0);
                l.productName = first.productName;
                l.company = first.company;
                l.spec = first.spec;
                l.repCode = first.repCode;
                l.itemCode = first.itemCode;
                l.specialMgmt = first.specialMgmt;
                if (rows.stream().allMatch(r -> !Texts.nz(r.cancelDate).isEmpty())) {
                    l.cancelDate = rows.stream().map(r -> r.cancelDate).max(Comparator.naturalOrder()).orElse(null);
                    l.cancelBefore = before(l.cancelDate, h);
                }
                if (rows.stream().allMatch(r -> Texts.finite(r.transferEnd))) {
                    l.transferEnd = rows.stream().map(r -> r.transferEnd).max(Comparator.naturalOrder()).orElse(null);
                    l.transferBefore = before(l.transferEnd, h);
                    if (first.itemCode != null && !first.itemCode.isBlank()) {
                        endedItemCodes.add(first.itemCode);
                    }
                }
                if (confirmed) {   // 함량·마약 비교는 연결이 확정된 품목만
                    l.strengthFlag = strength(h, first);
                    l.narcFlag = narcotic(h, first);
                }
            }
            links.add(l);
            linkOf.put(h.hospCode, l);
        }

        // 2단계: 후속 코드 (양도양수 종료 품목만)
        Map<String, List<StdRow>> byItem = group(fetch(versionId, endedItemCodes, std::findByItemCodes), r -> r.itemCode);
        for (HospItem h : items) {
            ItemLink l = linkOf.get(h.hospCode);
            if (l.transferEnd != null) {
                successor(l, h, linkedRows.get(h.hospCode), byItem);
            }
        }

        // 3단계: 규칙
        Map<String, Finding> f = new LinkedHashMap<>();
        Map<String, List<String>> dup = new LinkedHashMap<>();
        for (HospItem h : items) {
            ItemLink l = linkOf.get(h.hospCode);
            String c = l.curCode;
            if (!"9자리".equals(l.codeFormat)) {
                add(f, "CHK-001", h.hospCode, null, c, null);
            } else {
                dup.computeIfAbsent(c, k -> new ArrayList<>()).add(h.hospCode);
                if ("없음".equals(l.linkType)) {
                    add(f, "CHK-002", h.hospCode, null, c, null);
                } else if ("확인 필요".equals(l.linkType)) {
                    add(f, "LINK", h.hospCode, null, c + "|" + l.linkNote, l.linkNote.contains("업체명 다름") ? "업체명 다름" : "비교 불가");
                }
            }
            if (l.cancelDate != null) {
                add(f, "CHK-003", h.hospCode, null, c + "|" + l.cancelDate, l.cancelBefore ? "공고 전" : "공고 후");
            }
            if (l.transferEnd != null && l.cancelDate == null) {   // 모든 포장이 취소면 CHK-003으로만
                // 공고 후 종료 → 공고 후, 공고 전 종료인데 입찰 후보에 다른 코드가 있음 → 전환 중, 없음 → 우선 검토
                boolean others = h.cands().stream().anyMatch(x -> !x.equals(c));
                String p = !l.transferBefore ? "공고 후" : (others ? "전환 중" : "우선 검토");
                add(f, "CHK-004", h.hospCode, null, c + "|" + l.transferEnd, p);
            }
            if (l.narcFlag != null) {
                add(f, "CHK-010", h.hospCode, null, c + "|" + l.narcFlag, l.narcFlag);
            }
            if (l.strengthFlag != null) {
                add(f, "CHK-012", h.hospCode, null, c + "|" + h.spec, null);
            }
        }
        dup.forEach((code, members) -> {
            if (members.size() > 1) {
                members.forEach(m -> add(f, "CHK-005", m, code, code + "|" + members.size(), null));
            }
        });
        Map<String, Set<String>> stdSets = new LinkedHashMap<>();
        for (BidRow r : yearRows) {
            stdSets.computeIfAbsent(r.hospCode, k -> new TreeSet<>()).add(Texts.clean(r.stdCol));
        }
        stdSets.forEach((code, set) -> {
            if (set.size() > 1 && cur.containsKey(code)) {
                add(f, "CHK-006", code, null, String.join(" → ", set), null);
            }
        });
        mfdsMatches.forEach((code, notices) -> {
            if (cur.containsKey(code)) {
                add(f, "MFDS", code, null, String.join(",", notices), null);
            }
        });
        return new Result(links, f);
    }

    private void successor(ItemLink l, HospItem h, List<StdRow> oldRows, Map<String, List<StdRow>> byItem) {
        StdRow old = oldRows.get(0);
        String old8 = Texts.left(l.curCode, 8);
        List<StdRow> rows = new ArrayList<>();
        for (StdRow r : byItem.getOrDefault(old.itemCode, List.of())) {
            if (!r.std8.equals(old8) && Texts.nz(r.cancelDate).isEmpty() && !Texts.finite(r.transferEnd)) {
                rows.add(r);
            }
        }
        if (rows.isEmpty()) {
            return;
        }
        Map<String, List<StdRow>> prods = new LinkedHashMap<>();
        rows.forEach(r -> prods.computeIfAbsent(r.std8, k -> new ArrayList<>()).add(r));
        Set<String> oldNums = new HashSet<>(Texts.nums(old.productName));
        oldNums.addAll(Texts.nums(old.spec));
        Set<String> hospNums = Texts.nums(h.spec);
        List<String> cands = h.cands();
        String best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Map.Entry<String, List<StdRow>> e : prods.entrySet()) {
            StdRow first = e.getValue().get(0);
            Set<String> nm = new HashSet<>(Texts.nums(first.productName));
            nm.addAll(Texts.nums(first.spec));
            int s = 2 * intersect(nm, oldNums) + intersect(nm, hospNums);
            if (cands.stream().anyMatch(c -> c.startsWith(e.getKey()))) {
                s += 5;
            }
            if (e.getValue().stream().anyMatch(r -> r.productCode != null)) {
                s += 1;
            }
            if (s > bestScore) {
                bestScore = s;
                best = e.getKey();
            }
        }
        List<StdRow> rs = prods.get(best);
        StdRow rep = rs.stream().filter(r -> r.stdCode.equals(r.repCode)).findFirst().orElse(rs.get(0));
        TreeSet<String> real = new TreeSet<>();
        rs.forEach(r -> {
            if (r.productCode != null) {
                real.add(r.productCode);
            }
        });
        final String k8 = best;
        List<String> hit = cands.stream().filter(c -> c.startsWith(k8)).toList();
        if (!real.isEmpty()) {
            l.succCode = (!hit.isEmpty() && real.contains(hit.get(0))) ? hit.get(0) : real.first();
            l.succSrc = "심평원 제품코드";
        } else if (!hit.isEmpty()) {
            l.succCode = hit.get(0);
            l.succSrc = "입찰 후보 칸";
        } else {
            l.succCode = null;
            l.succSrc = "확인 필요";
        }
        l.succCompany = rep.company;
        l.succName = rep.productName;
        l.succRep = rep.stdCode;
        l.succS8 = k8;
        l.succAlt = prods.size();
        l.succInCand = !hit.isEmpty();
    }

    /** 병원 규격 숫자가 공식 규격·제품명 숫자와 하나도 겹치지 않으면 참고 표시. */
    private static String strength(HospItem h, StdRow r) {
        Set<String> hn = Texts.nums(h.spec);
        Set<String> on = new HashSet<>(Texts.nums(r.spec));
        on.addAll(Texts.nums(r.productName));
        if (!hn.isEmpty() && !on.isEmpty() && intersect(hn, on) == 0) {
            return "불일치 후보";
        }
        return null;
    }

    private static String narcotic(HospItem h, StdRow r) {
        String sp = Texts.nz(r.specialMgmt);
        boolean official = sp.contains("마약") && !sp.contains("한외");
        boolean hosp = Texts.nz(h.groupName).contains("마약");
        if (official && !hosp) {
            return "병원 표시 없음";
        }
        if (hosp && !official && !sp.isEmpty()) {
            return "공식 마약 아님";
        }
        return null;
    }

    private static boolean before(String date, HospItem h) {
        return date != null && h.firstNoticeDate != null && date.compareTo(h.firstNoticeDate.toString()) < 0;
    }

    private static int intersect(Set<String> a, Set<String> b) {
        int n = 0;
        for (String x : a) {
            if (b.contains(x)) {
                n++;
            }
        }
        return n;
    }

    private static void add(Map<String, Finding> f, String rule, String code, String group, String cause, String priority) {
        Finding x = new Finding(rule, code, group, Texts.cut(cause, 400), priority);
        f.put(x.key(), x);
    }

    private static List<StdRow> fetch(long versionId, Collection<String> codes,
                                      TriFunction<Long, Collection<String>, List<StdRow>> q) {
        List<StdRow> out = new ArrayList<>();
        List<String> list = new ArrayList<>(codes);
        for (int i = 0; i < list.size(); i += CHUNK) {
            out.addAll(q.apply(versionId, list.subList(i, Math.min(list.size(), i + CHUNK))));
        }
        return out;
    }

    private static Map<String, List<StdRow>> group(List<StdRow> rows, java.util.function.Function<StdRow, String> key) {
        Map<String, List<StdRow>> m = new LinkedHashMap<>();
        for (StdRow r : rows) {
            String k = key.apply(r);
            if (k != null) {
                m.computeIfAbsent(k, x -> new ArrayList<>()).add(r);
            }
        }
        return m;
    }

    @FunctionalInterface
    interface TriFunction<A, B, R> extends BiFunction<A, B, R> {
    }
}

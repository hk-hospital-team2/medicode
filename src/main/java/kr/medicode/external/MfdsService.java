package kr.medicode.external;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.check.CheckMapper;
import kr.medicode.check.CheckRecords.Existing;
import kr.medicode.check.CheckRecords.Version;
import kr.medicode.external.MfdsRecords.CollectResult;
import kr.medicode.external.MfdsRecords.Codes;
import kr.medicode.external.MfdsRecords.ItemCode;
import kr.medicode.external.MfdsRecords.Match;
import kr.medicode.external.MfdsRecords.Notice;
import kr.medicode.external.MfdsRecords.NoticeRaw;
import kr.medicode.external.MfdsRecords.NoticeRow;
import kr.medicode.external.MfdsRecords.Page;
import kr.medicode.external.MfdsRecords.Status;
import kr.medicode.external.MfdsRecords.StdRef;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 식약처 공급중단 수집과 원내 품목 대조(MDC-027, EXT-004·005).
 * 같은 보고는 한 번만 저장하고(다시 수집해도 중복 없음), 원내 품목에 걸린 것은 EXT-001 검토 대상으로 만든다.
 * 걸린 결과는 점검 재실행(MDC-020)과 같은 방식으로 신규·유지·재발·해소를 구분한다. 수집이 중간에 실패하면 모두 되돌린다.
 */
@Service
public class MfdsService {

    static final String RULE = "EXT-001";
    private static final int ROWS = 100;
    private static final int MAX_PAGES = 200;

    private final MfdsSource source;
    private final MfdsMapper mapper;
    private final CheckMapper checks;
    private final AuditService audit;
    private final JsonMapper json;

    public MfdsService(MfdsSource source, MfdsMapper mapper, CheckMapper checks, AuditService audit, JsonMapper json) {
        this.source = source;
        this.mapper = mapper;
        this.checks = checks;
        this.audit = audit;
        this.json = json;
    }

    /** 공급중단 보고를 모두 받아 저장하고 원내 품목과 대조한다 */
    @Transactional
    public CollectResult collect() {
        int fetched = 0, inserted = 0, skipped = 0;
        for (int pageNo = 1; pageNo <= MAX_PAGES; pageNo++) {
            Page p = MfdsParser.parse(json, source.supplyPage(pageNo, ROWS));
            for (Notice n : p.notices()) {
                inserted += mapper.insertIgnore(n);
            }
            fetched += p.notices().size();
            skipped += p.skipped();
            if (pageNo * ROWS >= p.totalCount() || p.notices().isEmpty() && p.skipped() == 0) {
                break;
            }
        }
        CollectResult r = recheck(fetched, inserted, skipped);
        audit.record("MFDS_COLLECT", "MFDS", String.valueOf(r.runId()), "공급중단 " + fetched + "건 받음, 새로 " + inserted
                + "건 저장, 건너뜀 " + skipped + ", 원내 품목에 걸린 보고 " + r.matched() + " / 신규 " + r.newCnt()
                + ", 유지 " + r.keepCnt() + ", 재발 " + r.reopenCnt() + ", 해소 " + r.resolvedCnt());
        return r;
    }

    /** 이미 저장된 보고로 EXT-001 만 다시 대조한다(표준코드 판이나 연결이 바뀐 뒤에도 쓸 수 있다) */
    @Transactional
    public CollectResult recheck(int fetched, int inserted, int skipped) {
        Version v = checks.findVersion(null).orElseThrow(() -> new MfdsException(HttpStatus.CONFLICT,
                "현재 표준코드 판이 없습니다. 표준코드를 먼저 적재하세요."));
        List<Match> matches = matches();
        checks.insertRun("MFDS", v.versionId());
        long runId = checks.lastInsertId();
        Map<String, Existing> before = new HashMap<>();
        for (Existing e : checks.existing(List.of(RULE))) {
            before.put(e.itemId() + "|" + e.groupKey(), e);
        }
        int newCnt = 0, keepCnt = 0, reopenCnt = 0;
        for (Match m : matches) {
            JsonNode raw = json.readTree(m.rawJson());
            String cause = "공급중단 보고 " + m.noticeKey() + " (공급중단일 " + MfdsParser.text(raw, "SUSPEND_DATE") + ")";
            String detail = json.writeValueAsString(detail(raw, m.noticeKey(), m.basis()));
            Existing e = before.remove(m.itemId() + "|" + m.noticeKey());
            if (e == null) {
                mapper.insertExt(runId, m.itemId(), m.noticeKey(), cause, detail, m.noticeId());
                newCnt++;
            } else if (!"RESOLVED".equals(e.runState()) && Objects.equals(e.causeValue(), cause)) {
                checks.updateResult(e.resultId(), runId, cause, detail, "URGENT", "KEEP", false);
                keepCnt++;
            } else {
                checks.updateResult(e.resultId(), runId, cause, detail, "URGENT", "REOPEN", true);
                reopenCnt++;
            }
        }
        List<Long> gone = before.values().stream().filter(e -> !"RESOLVED".equals(e.runState()))
                .map(Existing::resultId).toList();
        if (!gone.isEmpty()) {
            checks.resolve(gone, runId);
        }
        checks.finishRun(runId, newCnt, keepCnt, reopenCnt, gone.size());
        return new CollectResult(fetched, inserted, fetched - inserted, skipped, matches.size(), runId, newCnt, keepCnt,
                reopenCnt, gone.size());
    }

    /**
     * 저장된 공급중단 보고를 원내 품목과 맞춘다. 보고 한 칸에서 코드를 모두 풀어(MfdsParser.codes) 하나씩 본다.
     * STD: 13자리 표준코드의 4~12번째 자리, 또는 그 표준코드의 현재 판 행의 제품코드·대표코드가 품목 보험코드와 같음.
     * SEQ: 13자리 코드가 하나도 없고 9자리 값만 있을 때, 그 품목기준코드를 가진 현재 판 행의 제품코드·대표코드가 품목과 같음.
     */
    List<Match> matches() {
        Map<String, List<Long>> itemsByCode = new HashMap<>();
        for (ItemCode ic : mapper.itemCodes()) {
            if (ic.code() != null) {
                itemsByCode.computeIfAbsent(ic.code(), k -> new ArrayList<>()).add(ic.itemId());
            }
        }
        List<NoticeRaw> notices = mapper.supplyNotices();
        Map<Long, Codes> codesOf = new HashMap<>();
        Set<String> allStd = new LinkedHashSet<>();
        Set<String> allSeq = new LinkedHashSet<>();
        for (NoticeRaw n : notices) {
            Codes c = MfdsParser.codes(MfdsParser.text(json.readTree(n.rawJson()), "EDI_CODE"));
            codesOf.put(n.noticeId(), c);
            allStd.addAll(c.std13());
            if (c.std13().isEmpty()) {
                allSeq.addAll(c.seq9());
            }
        }
        Map<String, StdRef> stdMap = new HashMap<>();
        for (List<String> part : chunks(allStd)) {
            mapper.stdByCodes(part).forEach(r -> stdMap.put(r.stdCode(), r));
        }
        Map<String, List<StdRef>> seqMap = new HashMap<>();
        for (List<String> part : chunks(allSeq)) {
            mapper.stdBySeq(part).forEach(r -> seqMap.computeIfAbsent(r.itemSeq(), k -> new ArrayList<>()).add(r));
        }
        Map<String, Match> out = new LinkedHashMap<>();
        for (NoticeRaw n : notices) {
            Codes c = codesOf.get(n.noticeId());
            Set<String> candidates = new LinkedHashSet<>();
            String basis = "STD";
            for (String std : c.std13()) {
                candidates.add(std.substring(3, 12));
                StdRef r = stdMap.get(std);
                if (r != null) {
                    candidates.add(r.productCode());
                    candidates.add(r.rep9());
                }
            }
            if (c.std13().isEmpty()) {
                basis = "SEQ";
                for (String seq : c.seq9()) {
                    for (StdRef r : seqMap.getOrDefault(seq, List.of())) {
                        candidates.add(r.productCode());
                        candidates.add(r.rep9());
                    }
                }
            }
            for (String code : candidates) {
                for (Long itemId : itemsByCode.getOrDefault(code, List.of())) {
                    out.putIfAbsent(itemId + "|" + n.noticeKey(),
                            new Match(itemId, n.noticeId(), n.noticeKey(), n.rawJson(), basis));
                }
            }
        }
        return out.values().stream().sorted(java.util.Comparator.comparing(Match::itemId)
                .thenComparing(Match::noticeKey)).toList();
    }

    private static List<List<String>> chunks(Collection<String> values) {
        List<String> all = new ArrayList<>(values);
        List<List<String>> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i += 500) {
            out.add(all.subList(i, Math.min(i + 500, all.size())));
        }
        return out;
    }

    public Status status(boolean keyConfigured) {
        return new Status(keyConfigured, mapper.lastSuccess(), mapper.countNotices(), mapper.countOpenMatches());
    }

    public List<NoticeRow> recent() {
        return mapper.recent();
    }

    private static Map<String, Object> detail(JsonNode raw, String noticeKey, String basis) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("source", "식약처 의약품 생산·수입·공급중단 보고");
        d.put("noticeKey", noticeKey);
        d.put("matchBasis", basis);   // STD 표준코드로 맞음 / SEQ 품목기준코드로 맞음
        for (String f : List.of("ITEM_NAME", "ENTP_NAME", "EDI_CODE", "ITEM_SEQ", "LAST_SUPPLY_DATE", "SUSPEND_DATE",
                "SUSPEND_REASON")) {
            d.put(f, MfdsParser.text(raw, f));
        }
        return d;
    }
}

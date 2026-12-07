package kr.medicode.external;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.check.CheckMapper;
import kr.medicode.check.CheckRecords.Existing;
import kr.medicode.check.CheckRecords.Version;
import kr.medicode.external.MfdsRecords.CollectResult;
import kr.medicode.external.MfdsRecords.Match;
import kr.medicode.external.MfdsRecords.Notice;
import kr.medicode.external.MfdsRecords.NoticeRow;
import kr.medicode.external.MfdsRecords.Page;
import kr.medicode.external.MfdsRecords.Status;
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
        List<Match> matches = mapper.supplyMatches();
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
            String detail = json.writeValueAsString(detail(raw, m.noticeKey()));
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

    public Status status(boolean keyConfigured) {
        return new Status(keyConfigured, mapper.lastSuccess(), mapper.countNotices(), mapper.countOpenMatches());
    }

    public List<NoticeRow> recent() {
        return mapper.recent();
    }

    private static Map<String, Object> detail(JsonNode raw, String noticeKey) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("source", "식약처 의약품 생산·수입·공급중단 보고");
        d.put("noticeKey", noticeKey);
        for (String f : List.of("ITEM_NAME", "ENTP_NAME", "EDI_CODE", "ITEM_SEQ", "LAST_SUPPLY_DATE", "SUSPEND_DATE",
                "SUSPEND_REASON")) {
            d.put(f, MfdsParser.text(raw, f));
        }
        return d;
    }
}

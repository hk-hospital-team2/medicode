package kr.medicode.external;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import kr.medicode.common.Concurrency;
import kr.medicode.audit.AuditService;
import kr.medicode.check.CheckRecords.Finding;
import kr.medicode.check.CheckRunResult;
import kr.medicode.check.CheckService;
import kr.medicode.external.MfdsMatcher.Stored;
import kr.medicode.external.MfdsViews.CollectResult;
import kr.medicode.external.MfdsViews.Fetch;
import kr.medicode.external.MfdsViews.FetchStep;
import kr.medicode.external.MfdsViews.HitPage;
import kr.medicode.external.MfdsViews.MatchResult;
import kr.medicode.external.MfdsViews.NewNotice;
import kr.medicode.external.MfdsViews.RunCount;
import kr.medicode.external.MfdsViews.Status;
import kr.medicode.external.MfdsViews.StoredRow;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 식약처 공급중단·회수 수집과 원내 품목 대조(MDC-027).
 * <ol>
 *   <li>두 API를 끝까지 받는다({@link MfdsSource}, 실제로는 {@link MfdsClient}). 받는 동안은 DB 트랜잭션을 열지 않는다.</li>
 *   <li>한 트랜잭션에서: 공지를 (종류, 고유 값)으로 한 번만 저장 → 저장된 공지 전체를 원내 품목과 대조({@link MfdsMatcher})
 *       → 점검 결과(EXT-001·002)에 신규·유지·재발·해소로 적는다(점검 실행 MFDS, {@link CheckService#record}).</li>
 *   <li>수집할 때마다 mfds_fetch 에 한 줄. 실패해도 남기고(까닭만, 키·주소 없이) 이미 저장된 공지·결과는 그대로 둔다.
 *       화면은 마지막 성공 시각을 보여 주고, 다음 실행(정한 시각·[지금 수집])에서 다시 받는다.</li>
 * </ol>
 * 현재 표준코드 판이 없으면 공지만 저장하고 대조는 건너뛴다. 판이 바뀌거나 공고를 병합하면 저장된 공지로 다시 대조한다({@link MfdsListener}).
 */
@Service
public class MfdsService {

    private static final Logger log = LoggerFactory.getLogger(MfdsService.class);
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };
    private static final int RECENT_FETCHES = 10;

    private final MfdsMapper mapper;
    private final MfdsClient client;
    private final CheckService check;
    private final AuditService audit;
    private final JsonMapper json;
    private final TransactionTemplate tx;
    private final String cron;
    private final AtomicBoolean running = new AtomicBoolean();

    public MfdsService(MfdsMapper mapper, MfdsClient client, CheckService check, AuditService audit, JsonMapper json,
                       PlatformTransactionManager txManager, @Value("${medicode.mfds.cron:0 0 6 * * *}") String cron) {
        this.mapper = mapper;
        this.client = client;
        this.check = check;
        this.audit = audit;
        this.json = json;
        this.tx = new TransactionTemplate(txManager);
        this.cron = cron;
    }

    public boolean enabled() {
        return client.enabled();
    }

    /** trigger: SCHEDULE(정한 시각) / MANUAL([지금 수집]). requestedBy 는 누른 사람 로그인 ID(정한 시각이면 null) */
    public CollectResult collect(String trigger, String requestedBy) {
        return collect(trigger, requestedBy, client);
    }

    /** 받아 오는 곳을 바꿔 넣을 수 있게(시험) 나눈 본체 */
    public CollectResult collect(String trigger, String requestedBy, MfdsSource source) {
        if (!running.compareAndSet(false, true)) {
            throw new MfdsException(HttpStatus.CONFLICT, "이미 수집 중입니다. 끝난 뒤 다시 누르세요.");
        }
        try {
            // 같은 커넥션에서 LAST_INSERT_ID()를 읽도록 한 트랜잭션으로 묶는다
            long fetchId = tx.execute(s -> {
                mapper.insertFetch(trigger, requestedBy);
                return mapper.lastInsertId();
            });
            try {
                List<Map<String, Object>> supply = source.fetch(MfdsNotice.SUPPLY);
                List<Map<String, Object>> recall = source.fetch(MfdsNotice.RECALL);
                CollectResult r = Concurrency.retry(() -> tx.execute(s -> store(fetchId, supply, recall)));
                mapper.finishFetch(fetchId, true, r.supplyTotal(), r.recallTotal(), r.inserted(),
                        r.runId() == 0 ? null : r.matchedItems(), r.runId() == 0 ? null : r.runId(),
                        r.runId() == 0 ? "현재 표준코드 판이 없어 대조는 건너뜀" : null);
                audit.record("MFDS_COLLECT", "MFDS_FETCH", String.valueOf(fetchId), triggerLabel(trigger)
                        + ": 공급중단 " + r.supplyTotal() + "행 · 회수 " + r.recallTotal() + "행 받음, 새로 저장 " + r.inserted()
                        + (r.runId() == 0 ? " / 현재 판 없음, 대조 건너뜀"
                        : " / 걸린 원내 품목 " + r.matchedItems() + ", 검토 대상 신규 " + r.newCnt() + " · 유지 " + r.keepCnt()
                        + " · 재발 " + r.reopenCnt() + " · 해소 " + r.resolvedCnt()));
                return r;
            } catch (MfdsException e) {
                fail(fetchId, trigger, e.getMessage());
                throw e;
            } catch (RuntimeException e) {
                log.warn("식약처 공지 저장·대조 실패 fetchId={}", fetchId, e);
                String msg = "받은 공지를 저장·대조하다 오류가 났습니다. 이전 결과는 그대로입니다.";
                fail(fetchId, trigger, msg);
                throw new MfdsException(msg);
            }
        } finally {
            running.set(false);
        }
    }

    private void fail(long fetchId, String trigger, String message) {
        mapper.finishFetch(fetchId, false, null, null, null, null, null, MfdsNotice.cut(message, 500));
        audit.record("MFDS_COLLECT_FAIL", "MFDS_FETCH", String.valueOf(fetchId), triggerLabel(trigger) + ": " + message);
    }

    private CollectResult store(long fetchId, List<Map<String, Object>> supply, List<Map<String, Object>> recall) {
        int inserted = save(fetchId, MfdsNotice.SUPPLY, supply) + save(fetchId, MfdsNotice.RECALL, recall);
        if (!hasCurrentVersion()) {
            return new CollectResult(fetchId, supply.size(), recall.size(), inserted, 0, 0, 0, 0, 0, 0);
        }
        Matched m = matchAndRecord();
        CheckRunResult c = m.run();
        return new CollectResult(fetchId, supply.size(), recall.size(), inserted, m.items(), c.runId(), c.newCnt(),
                c.keepCnt(), c.reopenCnt(), c.resolvedCnt());
    }

    private int save(long fetchId, String source, List<Map<String, Object>> rows) {
        int inserted = 0;
        for (Map<String, Object> raw : rows) {
            MfdsNotice n = MfdsNotice.of(source, raw);
            if (n == null) {
                continue;
            }
            inserted += mapper.insertIgnore(n.source(), n.noticeKey(), n.itemSeq(), n.firstStdCode(), n.productName(),
                    n.company(), n.reason(), n.reportDate(), json.writeValueAsString(raw), fetchId);
        }
        return inserted;
    }

    record Matched(CheckRunResult run, int notices, int items) {
    }

    private Matched matchAndRecord() {
        List<Stored> stored = new ArrayList<>();
        for (StoredRow r : mapper.notices()) {
            MfdsNotice n = MfdsNotice.of(r.source(), json.readValue(r.rawJson(), MAP));
            if (n != null) {
                stored.add(new Stored(r.noticeId(), n));
            }
        }
        List<Finding> findings = MfdsMatcher.match(stored, mapper.targets(), LocalDate.now());
        Set<Long> items = new HashSet<>();
        findings.forEach(f -> items.add(f.itemId()));
        return new Matched(check.record("MFDS", MfdsMatcher.RULES, findings), stored.size(), items.size());
    }

    private boolean hasCurrentVersion() {
        return mapper.currentVersionCount() > 0;
    }

    /** 저장된 공지로만 다시 대조한다(API를 부르지 않음). 원내 품목·연결·표준코드 판이 바뀐 뒤 */
    @Transactional
    public MatchResult rematch() {
        if (!hasCurrentVersion()) {
            throw new MfdsException(HttpStatus.CONFLICT, "현재 표준코드 판이 없어 대조할 수 없습니다. 표준코드를 먼저 적재하세요.");
        }
        Matched m = matchAndRecord();
        CheckRunResult c = m.run();
        audit.record("MFDS_MATCH", "CHECK_RUN", String.valueOf(c.runId()), "저장된 식약처 공지 " + m.notices()
                + "건으로 다시 대조: 걸린 원내 품목 " + m.items() + ", 검토 대상 신규 " + c.newCnt() + " · 유지 " + c.keepCnt()
                + " · 재발 " + c.reopenCnt() + " · 해소 " + c.resolvedCnt());
        return new MatchResult(c.runId(), m.notices(), m.items(), c.newCnt(), c.keepCnt(), c.reopenCnt(), c.resolvedCnt());
    }

    /** 다른 트랜잭션이 끝난 뒤(이벤트) 따로 커밋·롤백 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MatchResult rematchAlone() {
        return rematch();
    }

    @Transactional(readOnly = true)
    public boolean hasNotices() {
        return mapper.countNotices(null) > 0;
    }

    @Transactional(readOnly = true)
    public Status status() {
        return new Status(client.enabled(), scheduleLabel(cron), mapper.lastFetch(true).orElse(null),
                mapper.lastFetch(false).orElse(null), mapper.countNotices(MfdsNotice.SUPPLY),
                mapper.countNotices(MfdsNotice.RECALL), mapper.countHits(MfdsMatcher.SUPPLY_RULE),
                mapper.countHits(MfdsMatcher.RECALL_RULE));
    }

    /** 가장 최근 수집이 실패했으면 그 수집(모든 화면 위 알림용, 한 줄 조회). 다음 수집이 성공하면 사라진다 */
    @Transactional(readOnly = true)
    public java.util.Optional<Fetch> lastFailure() {
        return mapper.lastFetch(false).filter(f -> !f.success());
    }

    @Transactional(readOnly = true)
    public List<Fetch> recentFetches() {
        return mapper.recentFetches(RECENT_FETCHES);
    }

    /**
     * 최근 수집마다 바로 앞 성공 수집과 비교(MDC-027 ① 전날과 비교). 맨 끝 줄의 앞 수집까지 보려고 하나 더 읽는다.
     */
    @Transactional(readOnly = true)
    public List<FetchStep> recentSteps() {
        List<Fetch> all = mapper.recentFetches(RECENT_FETCHES + 1);
        List<Long> runIds = all.stream().map(Fetch::runId).filter(Objects::nonNull).toList();
        Map<Long, RunCount> runs = runIds.isEmpty() ? Map.of()
                : mapper.runCounts(runIds).stream().collect(Collectors.toMap(RunCount::runId, r -> r));
        List<FetchStep> steps = new ArrayList<>();
        for (int i = 0; i < Math.min(all.size(), RECENT_FETCHES); i++) {
            Fetch f = all.get(i);
            Fetch prev = null;
            for (int j = i + 1; j < all.size() && prev == null; j++) {
                prev = all.get(j).success() ? all.get(j) : null;
            }
            RunCount run = f.runId() == null ? null : runs.get(f.runId());
            boolean both = f.success() && prev != null && f.supplyTotal() != null && prev.supplyTotal() != null;
            steps.add(new FetchStep(f, prev,
                    both ? f.supplyTotal() - prev.supplyTotal() : null,
                    both ? f.recallTotal() - prev.recallTotal() : null,
                    run == null ? null : run.newCnt() + run.reopenCnt(),
                    run == null ? null : run.resolvedCnt()));
        }
        return steps;
    }

    /** 한 수집에서 처음 저장한 공지(원내 품목에 걸린 것 먼저) limit 건까지 */
    @Transactional(readOnly = true)
    public List<NewNotice> newNotices(long fetchId, int limit) {
        return mapper.newNotices(fetchId, limit);
    }

    /** 탭 목록: ruleId(EXT-001·002, 그 밖은 둘 다)의 해소 안 된 원내 품목을 limit 건까지 */
    @Transactional(readOnly = true)
    public HitPage hits(String ruleId, int limit) {
        String r = ruleId != null && MfdsMatcher.RULES.contains(ruleId) ? ruleId : null;
        return new HitPage(mapper.hits(r, limit), mapper.countHits(r));
    }

    static String triggerLabel(String trigger) {
        return "SCHEDULE".equals(trigger) ? "정한 시각 수집" : "지금 수집";
    }

    /** "0 0 6 * * *" → "매일 06:00". 그 밖의 모양은 식 그대로 */
    static String scheduleLabel(String cron) {
        String[] p = cron == null ? new String[0] : cron.trim().split("\\s+");
        if (p.length == 6 && p[0].equals("0") && p[1].matches("\\d{1,2}") && p[2].matches("\\d{1,2}")
                && p[3].equals("*") && p[4].equals("*") && p[5].equals("*")) {
            return String.format("매일 %02d:%02d", Integer.parseInt(p[2]), Integer.parseInt(p[1]));
        }
        return "-".equals(cron) ? "꺼짐" : cron;
    }
}

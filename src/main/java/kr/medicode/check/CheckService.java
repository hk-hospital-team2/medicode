package kr.medicode.check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.check.CheckRecords.Existing;
import kr.medicode.check.CheckRecords.Finding;
import kr.medicode.check.CheckRecords.StdRow;
import kr.medicode.check.CheckRecords.Subject;
import kr.medicode.check.CheckRecords.Version;
import kr.medicode.check.CheckViews.ResultItem;
import kr.medicode.check.CheckViews.ResultRow;
import kr.medicode.check.CheckViews.RuleTab;
import kr.medicode.check.CheckViews.RunView;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 점검 실행(MDC-013~016, CHECK-007)과 재점검 구분(MDC-020). 판정은 {@link CheckRules}, 여기서는 결과를 이전 결과와 맞춰 적는다.
 * <ul>
 *   <li>처음 나온 (규칙, 품목, 그룹) → 신규(NEW), 미처리</li>
 *   <li>또 나왔고 원인 값이 같음 → 유지(KEEP), 처리 상태 그대로</li>
 *   <li>원인 값이 바뀜, 또는 해소됐다 다시 나옴 → 재발(REOPEN), 미처리로 되돌림</li>
 *   <li>이번에 안 나옴 → 해소(RESOLVED). 행은 지우지 않는다</li>
 * </ul>
 * 이 엔진이 돌리는 규칙(CHK-001~005)의 결과만 건드린다. 식약처 규칙(EXT) 등은 그대로 둔다.
 */
@Service
public class CheckService {

    /** 점검 결과 화면 한 쪽 건수 */
    public static final int PAGE_SIZE = 100;

    private static final int CHUNK = 500;
    private static final Set<String> STATUSES = Set.of("OPEN", "DONE", "EXCEPT");
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final CheckMapper mapper;
    private final AuditService audit;
    private final JsonMapper json;

    public CheckService(CheckMapper mapper, AuditService audit, JsonMapper json) {
        this.mapper = mapper;
        this.audit = audit;
        this.json = json;
    }

    /** trigger: LOAD(판 적재) / APPROVE(연결 승인) / MFDS / MANUAL(화면). versionId 가 null 이면 현재 판 */
    @Transactional
    public CheckRunResult run(String trigger, Long versionId) {
        mapper.lockChecks();   // 먼저 잡아야 아래 읽기가 앞선 점검 결과를 본다
        Version v = mapper.findVersion(versionId).orElseThrow(() -> versionId == null
                ? new CheckException(HttpStatus.CONFLICT, "현재 표준코드 판이 없습니다. 표준코드를 먼저 적재하세요.")
                : new CheckException(HttpStatus.NOT_FOUND, "그런 표준코드 판이 없습니다."));
        long vid = v.versionId();
        List<Finding> findings = evaluate(v, mapper.subjects(), mapper.linkedRows(vid), mapper.bidCodes());

        mapper.insertRun(trigger, vid);
        long runId = mapper.lastInsertId();
        int[] c = apply(runId, CheckRules.RULES, findings);
        int newCnt = c[0], keepCnt = c[1], reopenCnt = c[2], resolvedCnt = c[3];

        Map<String, Integer> byRule = new TreeMap<>(), byFlag = new TreeMap<>(), basis = new TreeMap<>();
        Set<String> groups = new LinkedHashSet<>();
        for (String rule : CheckRules.RULES) {
            byRule.put(rule, 0);
        }
        for (Finding f : findings) {
            byRule.merge(f.ruleId(), 1, Integer::sum);
            if (f.priorityFlag() != null) {
                byFlag.merge(f.ruleId() + " " + f.priorityFlag(), 1, Integer::sum);
            }
            if ("CHK-005".equals(f.ruleId())) {
                groups.add(f.groupKey());
            }
            if ("CHK-004".equals(f.ruleId())) {
                basis.merge(String.valueOf(f.detail().get("newCodeBasis")), 1, Integer::sum);
            }
        }
        CheckRunResult r = new CheckRunResult(runId, trigger, vid, v.baseDate(), newCnt, keepCnt, reopenCnt, resolvedCnt,
                byRule, byFlag, groups.size(), basis);
        audit.record("CHECK_RUN", "CHECK_RUN", String.valueOf(runId), "기준일 " + v.baseDate() + " 판, " + trigger
                + ": 규칙별 " + byRule + " (CHK-005 그룹 " + groups.size() + "), 우선 표시 " + byFlag
                + " / 신규 " + newCnt + ", 유지 " + keepCnt + ", 재발 " + reopenCnt + ", 해소 " + resolvedCnt);
        return r;
    }

    /**
     * 다른 곳(식약처 대조 등)에서 판정한 결과를 같은 방식(신규·유지·재발·해소)으로 적는다. rules 에 든 규칙의 결과만 건드린다.
     * 기준 판은 현재 판(MDC-029: 결과에 기준일을 남김). 현재 판이 없으면 409.
     */
    @Transactional
    public CheckRunResult record(String trigger, List<String> rules, List<Finding> findings) {
        mapper.lockChecks();
        Version v = mapper.findVersion(null).orElseThrow(() ->
                new CheckException(HttpStatus.CONFLICT, "현재 표준코드 판이 없습니다. 표준코드를 먼저 적재하세요."));
        for (Finding f : findings) {
            if (!rules.contains(f.ruleId())) {
                throw new IllegalArgumentException("규칙 " + f.ruleId() + " 은 " + rules + " 에 없습니다.");
            }
        }
        mapper.insertRun(trigger, v.versionId());
        long runId = mapper.lastInsertId();
        int[] c = apply(runId, rules, findings);
        Map<String, Integer> byRule = new TreeMap<>(), byFlag = new TreeMap<>();
        rules.forEach(rule -> byRule.put(rule, 0));
        for (Finding f : findings) {
            byRule.merge(f.ruleId(), 1, Integer::sum);
            if (f.priorityFlag() != null) {
                byFlag.merge(f.ruleId() + " " + f.priorityFlag(), 1, Integer::sum);
            }
        }
        CheckRunResult r = new CheckRunResult(runId, trigger, v.versionId(), v.baseDate(), c[0], c[1], c[2], c[3],
                byRule, byFlag, 0, Map.of());
        audit.record("CHECK_RUN", "CHECK_RUN", String.valueOf(runId), "기준일 " + v.baseDate() + " 판, " + trigger
                + ": 규칙별 " + byRule + ", 우선 표시 " + byFlag
                + " / 신규 " + c[0] + ", 유지 " + c[1] + ", 재발 " + c[2] + ", 해소 " + c[3]);
        return r;
    }

    /** 이번 결과를 이전 결과와 맞춰 적고 실행을 마친다. {신규, 유지, 재발, 해소} */
    private int[] apply(long runId, List<String> rules, List<Finding> findings) {
        Map<String, Existing> before = new HashMap<>();
        for (Existing e : mapper.existing(rules)) {
            before.put(e.ruleId() + "|" + e.itemId() + "|" + e.groupKey(), e);
        }
        int newCnt = 0, keepCnt = 0, reopenCnt = 0;
        for (Finding f : findings) {
            Existing e = before.remove(f.key());
            String detail = json.writeValueAsString(f.detail());
            if (e == null) {
                mapper.insertResult(runId, f.ruleId(), f.itemId(), f.groupKey(), f.causeValue(), detail, f.priorityFlag(),
                        f.mfdsNoticeId());
                newCnt++;
            } else if (!"RESOLVED".equals(e.runState()) && Objects.equals(e.causeValue(), f.causeValue())) {
                mapper.updateResult(e.resultId(), runId, f.causeValue(), detail, f.priorityFlag(), "KEEP", false,
                        f.mfdsNoticeId());
                keepCnt++;
            } else {
                mapper.updateResult(e.resultId(), runId, f.causeValue(), detail, f.priorityFlag(), "REOPEN", true,
                        f.mfdsNoticeId());
                reopenCnt++;
            }
        }
        List<Long> gone = before.values().stream().filter(e -> !"RESOLVED".equals(e.runState()))
                .map(Existing::resultId).toList();
        for (int i = 0; i < gone.size(); i += CHUNK) {
            mapper.resolve(gone.subList(i, Math.min(i + CHUNK, gone.size())), runId);
        }
        mapper.finishRun(runId, newCnt, keepCnt, reopenCnt, gone.size());
        return new int[] {newCnt, keepCnt, reopenCnt, gone.size()};
    }

    /** 판이 바뀐 뒤(이벤트)처럼 다른 트랜잭션이 끝난 다음에 돌릴 때. 따로 커밋·롤백하므로 실패해도 부른 쪽은 그대로다. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CheckRunResult runAlone(String trigger, Long versionId) {
        return run(trigger, versionId);
    }

    /**
     * 규칙 판정만(DB에 쓰지 않음). 점검 실행과 정확도 측정(MDC-025, 가상 품목)이 같은 판정을 쓴다.
     * rows 는 품목마다 맞는 표준코드 행(via P/R/S), bidCodes 는 공고 행마다 '표준코드' 열 값.
     */
    List<Finding> evaluate(Version v, List<Subject> subjects, List<StdRow> rows, List<CheckRecords.BidCode> bidCodes) {
        Map<Long, List<StdRow>> linked = CheckRules.cascade(rows);
        List<Finding> findings = new ArrayList<>();
        findings.addAll(CheckRules.chk001(subjects));
        findings.addAll(CheckRules.chk002(subjects, linked));
        findings.addAll(CheckRules.chk003(subjects, linked));
        findings.addAll(chk004(subjects, linked, v));
        findings.addAll(CheckRules.chk005(subjects));
        findings.addAll(CheckRules.chk006(bidCodes));
        findings.addAll(CheckRules.chk010(subjects, linked));
        findings.addAll(CheckRules.chk012(subjects, linked));
        return findings;
    }

    private List<Finding> chk004(List<Subject> subjects, Map<Long, List<StdRow>> linked, Version v) {
        List<Subject> hits = subjects.stream()
                .filter(s -> linked.containsKey(s.itemId()) && CheckRules.transferEnded(linked.get(s.itemId()), v.baseDate()))
                .toList();
        Set<String> seqs = new LinkedHashSet<>();
        hits.forEach(s -> linked.get(s.itemId()).stream().map(StdRow::itemSeq).filter(Objects::nonNull).forEach(seqs::add));
        List<StdRow> bySeq = new ArrayList<>();
        List<String> all = List.copyOf(seqs);
        for (int i = 0; i < all.size(); i += CHUNK) {
            bySeq.addAll(mapper.rowsBySeq(v.versionId(), all.subList(i, Math.min(i + CHUNK, all.size()))));
        }
        return hits.stream().map(s -> CheckRules.chk004(s, linked.get(s.itemId()), bySeq, v.baseDate())).toList();
    }

    @Transactional(readOnly = true)
    public List<RuleTab> tabs() {
        return mapper.ruleTabs();
    }

    @Transactional(readOnly = true)
    public List<ResultItem> results(String ruleId, boolean includeResolved) {
        return results(ruleId, includeResolved, null, false);
    }

    /** 처리 상태(OPEN·DONE·EXCEPT, 그 밖은 거르지 않음)와 우선 검토로 거른다(SCR-07 거르기) */
    @Transactional(readOnly = true)
    public List<ResultItem> results(String ruleId, boolean includeResolved, String status, boolean urgent) {
        return results(ruleId, includeResolved, status, urgent, false, null);
    }

    /** oldest: 처음 걸린 날이 이른 것부터(며칠째 미처리인지 보고 오래된 것부터 처리) */
    @Transactional(readOnly = true)
    public List<ResultItem> results(String ruleId, boolean includeResolved, String status, boolean urgent, boolean oldest,
                                    String q) {
        String st = status != null && STATUSES.contains(status) ? status : null;
        return mapper.results(ruleId, includeResolved, st, urgent, oldest, query(q), null, null).stream()
                .map(r -> new ResultItem(r, detail(r))).toList();
    }

    /** 화면 한 쪽(PAGE_SIZE 건). 쪽 번호는 1 ~ 마지막 쪽으로 맞춘다. CHK-005 그룹이 쪽 경계에서 나뉠 수 있다(처리는 그룹 전체) */
    @Transactional(readOnly = true)
    public CheckViews.ResultPage resultPage(String ruleId, boolean includeResolved, String status, boolean urgent,
                                            boolean oldest, String q, int page) {
        String st = status != null && STATUSES.contains(status) ? status : null;
        String qq = query(q);
        long total = mapper.resultCount(ruleId, includeResolved, st, urgent, qq);
        int pages = (int) Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int p = Math.min(Math.max(1, page), pages);
        List<ResultItem> items = mapper.results(ruleId, includeResolved, st, urgent, oldest, qq, (p - 1) * PAGE_SIZE, PAGE_SIZE)
                .stream().map(r -> new ResultItem(r, detail(r))).toList();
        return new CheckViews.ResultPage(items, total, p, PAGE_SIZE);
    }

    /** 원내코드·성분명 검색어: 앞뒤 공백을 빼고, 비었으면 null(거르지 않음) */
    static String query(String q) {
        // LIKE 특수문자(\ % _)는 글자 그대로 찾는다
        return q == null || q.isBlank() ? null : q.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Transactional(readOnly = true)
    public Optional<RunView> latestRun() {
        return mapper.latestRun();
    }

    /** 품목 ID → 승인 대기 제안 번호 */
    public Map<Long, Long> pendingProposals() {
        Map<Long, Long> out = new HashMap<>();
        mapper.pendingProposals().forEach(p -> out.put(p.itemId(), p.proposalId()));
        return out;
    }

    private Map<String, Object> detail(ResultRow r) {
        if (r.detailJson() == null || r.detailJson().isBlank()) {
            return Map.of();
        }
        return json.readValue(r.detailJson(), MAP);
    }
}

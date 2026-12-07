package com.medicode.check;

import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.check.CheckEngine.Finding;
import com.medicode.check.CheckModels.CheckResult;
import com.medicode.check.CheckModels.CheckRun;
import com.medicode.check.CheckModels.ItemLink;
import com.medicode.check.CheckModels.Override;
import com.medicode.check.CheckModels.RuleStat;
import com.medicode.check.CheckModels.RunItem;
import com.medicode.common.BusinessException;
import com.medicode.common.PermissionDeniedException;
import com.medicode.common.Texts;
import com.medicode.mfds.MfdsMapper;
import com.medicode.stdcode.StdMapper;
import com.medicode.stdcode.StdModels.StdVersion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 점검 실행과 결과 처리.
 * 재점검 결과는 신규·유지·재발·해소로 나눈다 (운영 규칙 3.8.1).
 * <ul>
 *   <li>신규: 이번에 새로 걸림 → 미처리</li>
 *   <li>유지: 전에도 걸렸고 원인 값이 같음(또는 아직 미처리) → 상태 유지</li>
 *   <li>재발: 처리했는데 원인 값이 바뀜 → 미처리로 되돌림</li>
 *   <li>해소: 이번에는 걸리지 않음 → 비활성</li>
 * </ul>
 */
@Service
public class CheckService {

    private final CheckMapper mapper;
    private final CheckEngine engine;
    private final BidMapper bids;
    private final StdMapper std;
    private final MfdsMapper mfds;
    private final AuditService audit;

    public CheckService(CheckMapper mapper, CheckEngine engine, BidMapper bids, StdMapper std, MfdsMapper mfds,
                        AuditService audit) {
        this.mapper = mapper;
        this.engine = engine;
        this.bids = bids;
        this.std = std;
        this.mfds = mfds;
        this.audit = audit;
    }

    @Transactional
    public synchronized CheckRun recheck(String trigger, AppUser user) {
        StdVersion v = std.current();
        List<HospItem> items = bids.items();
        if (v == null || items.isEmpty()) {
            return null;
        }
        Map<String, String> overrides = new HashMap<>();
        for (Override o : mapper.overrides()) {
            overrides.put(o.hospCode, o.toCode);
        }
        Map<String, List<String>> matches = new HashMap<>();
        mfds.matches().forEach(m -> matches.computeIfAbsent(m.hospCode, k -> new ArrayList<>()).add(String.valueOf(m.noticeId)));
        Integer year = bids.latestYear();
        CheckEngine.Result res = engine.compute(v.versionId, items, overrides,
            year == null ? List.of() : bids.rowsOfYear(year), matches);

        mapper.clearLinks();
        List<ItemLink> links = res.links();
        for (int i = 0; i < links.size(); i += 300) {
            mapper.insertLinks(links.subList(i, Math.min(links.size(), i + 300)));
        }

        CheckRun run = new CheckRun();
        run.triggerText = Texts.cut(trigger, 200);
        run.versionId = v.versionId;
        run.runBy = user == null ? "시스템" : user.name;
        mapper.insertRun(run);

        Map<String, CheckResult> existing = new HashMap<>();
        for (CheckResult r : mapper.allResults()) {
            existing.put(r.ruleId + ":" + r.hospCode, r);
        }
        java.util.Set<String> reopenedGroups = new java.util.HashSet<>();
        Map<String, CheckResult> touched = new HashMap<>();
        for (Finding f : res.findings().values()) {
            CheckResult old = existing.remove(f.key());
            if (old == null) {
                CheckResult n = new CheckResult();
                n.ruleId = f.ruleId();
                n.hospCode = f.hospCode();
                n.groupKey = f.groupKey();
                n.cause = f.cause();
                n.priority = f.priority();
                n.firstRunId = run.runId;
                n.lastRunId = run.runId;
                mapper.insertResult(n);
                runItem(run, f, "신규");
                run.cntNew++;
                continue;
            }
            String kind;
            if (!old.active) {
                kind = "신규";
                old.status = "미처리";
                old.memo = null;
                old.processedBy = null;
                old.processedAt = null;
            } else if (!"미처리".equals(old.status) && !Texts.nz(old.cause).equals(Texts.nz(f.cause()))) {
                kind = "재발";
                old.memo = "원인 값 변경으로 재발 (이전 처리: " + old.status + ")";
                old.status = "미처리";
            } else {
                kind = "유지";
            }
            old.active = true;
            old.groupKey = f.groupKey();
            old.cause = f.cause();
            old.priority = f.priority();
            old.lastRunId = run.runId;
            mapper.updateResult(old);
            if ("재발".equals(kind) && "CHK-005".equals(old.ruleId) && old.groupKey != null) {
                reopenedGroups.add(old.groupKey);
            }
            touched.put(old.ruleId + ":" + old.hospCode, old);
            switch (kind) {
                case "신규" -> {
                    run.cntNew++;
                    runItem(run, f, kind);
                }
                case "재발" -> {
                    run.cntReopen++;
                    runItem(run, f, kind);
                }
                default -> run.cntKeep++;
            }
        }
        // 중복 후보(CHK-005)는 그룹 단위로 처리하므로, 한 품목이 재발하면 같은 그룹의 처리도 함께 되돌린다.
        for (CheckResult r : touched.values()) {
            if ("CHK-005".equals(r.ruleId) && reopenedGroups.contains(r.groupKey) && !"미처리".equals(r.status)) {
                r.memo = "같은 그룹 품목 재발로 다시 확인 (이전 처리: " + r.status + ")";
                r.status = "미처리";
                mapper.updateResult(r);
                RunItem ri = new RunItem();
                ri.runId = run.runId;
                ri.ruleId = r.ruleId;
                ri.hospCode = r.hospCode;
                ri.kind = "재발";
                mapper.insertRunItem(ri);
                run.cntReopen++;
                run.cntKeep--;
            }
        }
        for (CheckResult gone : existing.values()) {
            if (gone.active) {
                gone.active = false;
                gone.lastRunId = run.runId;
                mapper.updateResult(gone);
                RunItem ri = new RunItem();
                ri.runId = run.runId;
                ri.ruleId = gone.ruleId;
                ri.hospCode = gone.hospCode;
                ri.kind = "해소";
                mapper.insertRunItem(ri);
                run.cntResolved++;
            }
        }
        run.totalActive = res.findings().size();
        mapper.updateRun(run);
        String summary = "신규 " + run.cntNew + " · 유지 " + run.cntKeep + " · 재발 " + run.cntReopen + " · 해소 " + run.cntResolved;
        audit.log(user, "자동 재점검", trigger, "기준일 " + v.baseDate + " · 규칙 " + CheckModels.RULES.size() + "개 · " + summary);
        return run;
    }

    private void runItem(CheckRun run, Finding f, String kind) {
        RunItem ri = new RunItem();
        ri.runId = run.runId;
        ri.ruleId = f.ruleId();
        ri.hospCode = f.hospCode();
        ri.kind = kind;
        mapper.insertRunItem(ri);
    }

    /**
     * 점검 결과 처리. 근거 메모가 없으면 저장하지 않는다. CHK-005는 같은 그룹을 함께 처리한다.
     * @return 처리한 원내코드 목록
     */
    @Transactional
    public List<String> process(String ruleId, List<String> codes, String status, String memo, AppUser user) {
        if (!user.canProcess()) {
            throw new PermissionDeniedException("담당자·관리자만 처리할 수 있습니다.");
        }
        if (!CheckModels.STATUSES.contains(status) || "미처리".equals(status)) {
            throw new BusinessException("처리 구분을 선택하세요.");
        }
        if ("코드 대상 아님".equals(status) && !"CHK-001".equals(ruleId)) {
            throw new BusinessException("'코드 대상 아님'은 CHK-001(코드 형식)에서만 쓸 수 있습니다.");
        }
        if (memo == null || memo.isBlank()) {
            throw new BusinessException("근거를 입력해야 저장됩니다.");
        }
        Texts.requireMaxLength(memo, "근거는");
        List<String> targets = new ArrayList<>();
        for (String code : codes) {
            CheckResult r = mapper.result(ruleId, code);
            if (r == null || !r.active) {
                continue;
            }
            if ("CHK-005".equals(ruleId) && r.groupKey != null) {
                for (String m : mapper.groupMembers(ruleId, r.groupKey)) {
                    if (!targets.contains(m)) {
                        targets.add(m);
                    }
                }
            } else if (!targets.contains(code)) {
                targets.add(code);
            }
        }
        if (targets.isEmpty()) {
            throw new BusinessException("처리할 검토 대상이 없습니다.");
        }
        for (String code : targets) {
            mapper.process(ruleId, code, status, memo.trim(), user.name);
            audit.log(user, status, ruleId + " " + code, memo.trim() + (targets.size() > 1 ? " (" + targets.size() + "건 함께 처리)" : ""));
        }
        return targets;
    }

    /** 대시보드 문제 건수: CHK-001·002·003·004·006·010 미처리 + CHK-005 미처리 그룹 수 (CHK-012·식약처 제외). */
    public int openProblems() {
        int n = 0;
        for (RuleStat s : mapper.ruleStats()) {
            if ("CHK-005".equals(s.ruleId)) {
                n += s.openGroups;
            } else if (CheckModels.rule(s.ruleId).problem()) {
                n += s.open;
            }
        }
        return n;
    }

    public Map<String, RuleStat> ruleStats() {
        Map<String, RuleStat> m = new HashMap<>();
        for (RuleStat s : mapper.ruleStats()) {
            m.put(s.ruleId, s);
        }
        for (CheckModels.Rule r : CheckModels.RULES) {
            m.computeIfAbsent(r.id(), id -> {
                RuleStat s = new RuleStat();
                s.ruleId = id;
                return s;
            });
        }
        return m;
    }
}

package com.medicode.approval;

import com.medicode.approval.ProposalMapper.Proposal;
import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels.CheckRun;
import com.medicode.check.CheckModels.ItemLink;
import com.medicode.check.CheckModels.Override;
import com.medicode.check.CheckService;
import com.medicode.common.BusinessException;
import com.medicode.common.PermissionDeniedException;
import com.medicode.common.Texts;
import com.medicode.stdcode.StdMapper;
import com.medicode.stdcode.StdModels.StdRow;
import com.medicode.stdcode.StdModels.StdVersion;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 연결 변경 제안 → 승인·반려 → 현재 연결 반영 → 재점검 (MDC-012, 운영 규칙 3.8.2).
 * 제안한 사람은 그 건을 승인·반려할 수 없다 (2026-12-01 팀 결정, 설정으로 끌 수 없음).
 */
@Service
public class ProposalService {

    private final ProposalMapper mapper;
    private final CheckMapper checks;
    private final CheckService checkService;
    private final BidMapper bids;
    private final StdMapper std;
    private final AuditService audit;

    public ProposalService(ProposalMapper mapper, CheckMapper checks, CheckService checkService, BidMapper bids,
                           StdMapper std, AuditService audit) {
        this.mapper = mapper;
        this.checks = checks;
        this.checkService = checkService;
        this.bids = bids;
        this.std = std;
        this.audit = audit;
    }

    /** 코드 확인 결과. level: g(확인됨) · a(주의) · r(승인 불가/경고) */
    public record CodeCheck(boolean ok, String level, String message) {
    }

    @Transactional
    public Proposal propose(String hospCode, String toCode, String reason, AppUser user) {
        if (!user.canProcess()) {
            throw new PermissionDeniedException("담당자·관리자만 제안할 수 있습니다.");
        }
        HospItem item = bids.item(hospCode);
        if (item == null) {
            throw new BusinessException("원내코드를 찾을 수 없습니다: " + hospCode);
        }
        String to = Texts.clean(toCode);
        if (!Texts.isCode9(to)) {
            throw new BusinessException("보험코드는 9자리 숫자여야 합니다.");
        }
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("근거를 입력해 주세요.");
        }
        Texts.requireMaxLength(reason, "근거는");
        if (mapper.pendingOf(hospCode) > 0) {
            throw new BusinessException("이 품목에는 이미 승인 대기 중인 제안이 있습니다.");
        }
        Override o = checks.override(hospCode);
        Proposal p = new Proposal();
        p.hospCode = hospCode;
        p.fromCode = o != null ? o.toCode : item.stdCol;
        p.toCode = to;
        p.reason = reason.trim();
        p.proposerId = user.userId;
        p.proposerName = user.name;
        mapper.insert(p);
        audit.log(user, "연결 변경 제안", hospCode, p.fromCode + " → " + to + " · " + p.reason);
        return p;
    }

    /** 승인 전 자동 확인: 9자리 · 현재 코드와 다름 · 최신 표준코드에 있음 · 취소/양도양수 종료 코드 아님. */
    public CodeCheck check(Proposal p) {
        if (!Texts.isCode9(p.toCode)) {
            return new CodeCheck(false, "r", "새 코드가 9자리 숫자가 아닙니다.");
        }
        ItemLink cur = checks.link(p.hospCode);
        boolean confirmLink = cur != null && "확인 필요".equals(cur.linkType);
        if (p.toCode.equals(Texts.clean(p.fromCode)) && !confirmLink) {
            return new CodeCheck(false, "r", "현재 코드와 같습니다.");
        }
        StdVersion v = std.current();
        if (v == null) {
            return new CodeCheck(false, "r", "심평원 표준코드가 적재되지 않았습니다.");
        }
        List<StdRow> rows = std.findByProductCodes(v.versionId, List.of(p.toCode));
        String how = "심평원 제품코드와 일치";
        if (rows.isEmpty()) {
            rows = std.findByStd9(v.versionId, List.of(p.toCode));
            how = "표준코드 안 9자리와 일치";
        }
        boolean only8 = false;
        if (rows.isEmpty()) {
            rows = std.findByStd8(v.versionId, List.of(p.toCode.substring(0, 8)));
            how = "앞 8자리(업체·품목)만 일치";
            only8 = true;
        }
        if (rows.isEmpty()) {
            return new CodeCheck(false, "r", "최신 표준코드(" + v.baseDate + ")에 없는 코드입니다.");
        }
        if (rows.stream().allMatch(r -> !Texts.nz(r.cancelDate).isEmpty())) {
            return new CodeCheck(false, "r", "허가 취소된 코드입니다.");
        }
        if (rows.stream().allMatch(r -> Texts.finite(r.transferEnd))) {
            return new CodeCheck(false, "r", "양도양수로 사용이 끝난 코드입니다.");
        }
        ItemLink l = cur;
        String name = rows.get(0).productName + " · " + rows.get(0).company;
        if (confirmLink && p.toCode.equals(Texts.clean(p.fromCode))) {
            // MDC-010: 업체명 확인이 안 된 포장코드 연결을 사람이 확인해 확정한다
            return new CodeCheck(true, "a", "현재 코드로 연결 확정 (" + how + ") · " + l.linkNote + " · " + name);
        }
        if (l != null && p.toCode.equals(l.succCode)) {
            return new CodeCheck(true, "g", "후속 코드와 일치 (근거: " + l.succSrc + ") · " + name);
        }
        if (only8) {
            return new CodeCheck(true, "a", how + ". 9번째 자리는 심평원 파일에서 확인하세요 · " + name);
        }
        return new CodeCheck(true, l != null && l.succS8 != null && !p.toCode.startsWith(l.succS8) ? "r" : "g",
            how + (l != null && l.succS8 != null && !p.toCode.startsWith(l.succS8) ? " · 후속 제품과 다른 코드입니다. 근거를 다시 확인하세요" : "")
                + " · " + name);
    }

    /** 승인: 현재 연결 반영(이전 연결은 폐기로 보존) 후 재점검. 반려: 사유 필수, 품목은 미처리로 남는다. */
    @Transactional
    public CheckRun decide(long proposalId, boolean approve, String opinion, AppUser user) {
        if (!user.canApprove()) {
            throw new PermissionDeniedException("승인자·관리자만 결재할 수 있습니다.");
        }
        Proposal p = mapper.find(proposalId);
        if (p == null || !"승인 대기".equals(p.status)) {
            throw new BusinessException("이미 처리된 제안입니다.");
        }
        if (p.proposerId.equals(user.userId)) {
            throw new PermissionDeniedException("본인이 제안한 건은 승인·반려할 수 없습니다 (제안 " + proposalId + ").");
        }
        String op = opinion == null ? "" : opinion.trim();
        if (!approve && op.isEmpty()) {
            throw new BusinessException("반려 사유를 승인 의견에 입력해 주세요.");
        }
        if (approve) {
            CodeCheck ck = check(p);
            if (!ck.ok()) {
                throw new BusinessException("승인할 수 없습니다: " + ck.message());
            }
        }
        p.status = approve ? "승인" : "반려";
        p.decidedById = user.userId;
        p.decidedBy = user.name;
        Texts.requireMaxLength(op, "승인 의견은");
        p.opinion = op;
        if (mapper.decide(p) == 0) {
            throw new BusinessException("이미 처리된 제안입니다.");
        }
        audit.log(user, "제안 " + p.status, p.hospCode, p.fromCode + " → " + p.toCode + (op.isEmpty() ? "" : " · " + op));
        if (!approve) {
            return null;
        }
        Override o = new Override();
        o.hospCode = p.hospCode;
        o.fromCode = p.fromCode;
        o.toCode = p.toCode;
        o.proposalId = p.proposalId;
        o.approvedBy = user.name;
        checks.saveOverride(o);
        audit.log(user, "현재 연결 반영", p.hospCode, p.fromCode + " → " + p.toCode + " (이전 연결 폐기 보존)");
        return checkService.recheck("승인 후 재점검 · " + p.hospCode, user);
    }

    public List<Proposal> list(String status) {
        return mapper.list(status);
    }

    public Proposal find(long id) {
        return mapper.find(id);
    }

    public int pendingCount() {
        return mapper.pendingCount();
    }

    public List<Proposal> approved() {
        return mapper.approved();
    }
}

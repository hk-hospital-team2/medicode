package kr.medicode.review;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.common.Concurrency;
import kr.medicode.check.CheckRunResult;
import kr.medicode.check.CheckService;
import kr.medicode.item.ItemMapper;
import kr.medicode.external.MfdsService;
import kr.medicode.item.ItemService;
import kr.medicode.item.ItemViews.StdInfo;
import kr.medicode.review.ProposalViews.ApproveResult;
import kr.medicode.review.ProposalViews.Check;
import kr.medicode.review.ProposalViews.ItemTarget;
import kr.medicode.review.ProposalViews.Ingredient;
import kr.medicode.review.ProposalViews.Precheck;
import kr.medicode.review.ProposalViews.ProposalDetail;
import kr.medicode.review.ProposalViews.ProposalRow;
import kr.medicode.web.TextFormat;
import tools.jackson.databind.json.JsonMapper;

/**
 * 연결 변경 제안·승인·반려(MDC-012, REVIEW-001~006). 제안한 사람은 자기 제안을 승인·반려할 수 없다(MDC-002).
 * <ul>
 *   <li>제안: 담당자·관리자가 새 보험코드(9자리)와 근거로. 품목마다 대기 제안은 하나(409)</li>
 *   <li>승인 전 확인 3가지: 9자리 숫자 / 현재 판에 있음(제품코드 → 대표코드 → 포장코드) / 맞는 포장이 모두 취소·양도양수 종료는 아님</li>
 *   <li>승인: 한 트랜잭션에서 이전 연결 보존(is_current = FALSE) → 새 연결(MANUAL) → 감사 기록 → 재점검(APPROVE).
 *       재점검은 전체를 돌린다(CHK-005 같은 그룹 판정이 다른 품목과 엮여 있어서. 실제 1,803개 1초 남짓)</li>
 *   <li>승인과 자동 연결은 app_lock 행 잠금으로 차례로 돈다(지금 연결 UNIQUE 경합 방지)</li>
 *   <li>반려: 사유 필수</li>
 * </ul>
 * 본인 제안 결재 시도(403)와 확인 실패(422)는 기록을 남기고 되돌리지 않는다(쓰기 전에 거른다).
 */
@Service
public class ProposalService {

    static final int MAX_TEXT = 500;
    private static final Pattern NINE = Pattern.compile("\\d{9}");
    private static final Set<String> STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");

    private final ProposalMapper mapper;
    private final ItemMapper items;
    private final CheckService check;
    private final AuditService audit;
    private final JsonMapper json;
    private final MfdsService mfds;

    public ProposalService(ProposalMapper mapper, ItemMapper items, CheckService check, AuditService audit,
                           JsonMapper json, MfdsService mfds) {
        this.mapper = mapper;
        this.items = items;
        this.check = check;
        this.audit = audit;
        this.json = json;
        this.mfds = mfds;
    }

    /** REVIEW-001: 201 제안 번호 / 400 입력 / 404 품목 없음 / 409 대기 제안 있음 */
    @Transactional
    public long create(Long itemId, String newInsCode, String reason, Long sourceResultId) {
        if (itemId == null) {
            throw new ProposalException(HttpStatus.BAD_REQUEST, "품목을 고르세요.");
        }
        if (mapper.lockItem(itemId).isEmpty()) {
            throw new ProposalException(HttpStatus.NOT_FOUND, "그런 품목이 없습니다.");
        }
        ItemTarget item = mapper.item(itemId)
                .orElseThrow(() -> new ProposalException(HttpStatus.NOT_FOUND, "그런 품목이 없습니다."));
        String code = normalizeCode(newInsCode);
        if (code == null || !NINE.matcher(code).matches()) {
            throw new ProposalException(HttpStatus.BAD_REQUEST, "새 보험코드는 9자리 숫자로 적어 주세요.");
        }
        if (code.equals(item.insCode())) {
            throw new ProposalException(HttpStatus.BAD_REQUEST, "지금 보험코드와 같습니다.");
        }
        String why = text(reason, "근거를 적어 주세요. 제안에는 근거가 꼭 있어야 합니다.", "근거");
        if (sourceResultId != null && !mapper.resultItem(sourceResultId).map(itemId::equals).orElse(false)) {
            throw new ProposalException(HttpStatus.BAD_REQUEST, "출발한 검토 대상이 이 품목 것이 아닙니다.");
        }
        Optional<Long> pending = mapper.pendingId(itemId);
        if (pending.isPresent()) {
            throw new ProposalException(HttpStatus.CONFLICT,
                    "이 품목에는 승인을 기다리는 제안(#" + pending.get() + ")이 있습니다. 결재가 끝난 뒤 다시 제안하세요.");
        }
        try {
            mapper.insert(itemId, item.insCode(), code, why, sourceResultId, me());
        } catch (DuplicateKeyException e) {
            // 위 확인과 넣기 사이에 다른 요청이 먼저 넣었다(두 번 누르기 등). uk_link_proposal_pending 이 막는다
            throw new ProposalException(HttpStatus.CONFLICT,
                    "이 품목에는 이미 승인을 기다리는 제안이 있습니다. 결재가 끝난 뒤 다시 제안하세요.");
        }
        long id = mapper.lastInsertId();
        audit.record("PROPOSAL_CREATE", "LINK_PROPOSAL", String.valueOf(id),
                item.hospCode() + ": " + (item.insCode() == null ? "(없음)" : item.insCode()) + " → " + code + ", 근거: " + why);
        return id;
    }

    /** REVIEW-003: status 가 PENDING·APPROVED·REJECTED 가 아니면 모두 */
    @Transactional(readOnly = true)
    public List<ProposalRow> list(String status) {
        return mapper.list(status != null && STATUSES.contains(status) ? status : null, null);
    }

    /** 담당자: 내가 낸 제안만(결과·반려 사유를 보려고). 결재는 여전히 승인자·관리자만 */
    public List<ProposalRow> listMine(String status) {
        String login = currentLogin();
        return login == null ? List.of() : mapper.list(status != null && STATUSES.contains(status) ? status : null, login);
    }

    /** 연결 변경 CSV(MDC-023): 개수 제한 없이. 모르는 상태 값은 '모두'로 본다 */
    public List<ProposalRow> exportRows(String status) {
        return mapper.exportRows(status != null && STATUSES.contains(status) ? status : null);
    }

    /** REVIEW-004: 승인자·관리자 또는 제안자. 승인 전 확인은 지금 현재 판으로 다시 본다 */
    @Transactional(readOnly = true)
    public ProposalDetail detail(long id, boolean decider) {
        ProposalRow p = find(id);
        String login = currentLogin();
        boolean mine = login != null && login.equals(p.proposedByLogin());
        if (!decider && !mine) {
            throw new ProposalException(HttpStatus.FORBIDDEN, "승인자·관리자나 제안한 사람만 볼 수 있습니다.");
        }
        Long vid = items.currentVersionId().orElse(null);
        List<StdInfo> newStd = stdRows(vid, p.newInsCode());
        List<StdInfo> oldStd = stdRows(vid, p.oldInsCode());
        return new ProposalDetail(p, precheck(p.newInsCode()), newStd, oldStd, mine, ingredient(vid, p.oldInsCode(), p.newInsCode()));
    }

    /** REVIEW-005: 200 결과 / 403 본인 제안 / 404 / 409 이미 결재 / 422 확인 실패 */
    @Transactional(noRollbackFor = ProposalException.class)
    public ApproveResult approve(long id) {
        mapper.lockLinks();   // 자동 연결과 겹치지 않게(같은 품목 지금 연결 둘 → 500 방지)
        ProposalRow p = decidable(id, "PROPOSAL_APPROVE");
        Precheck pc = precheck(p.newInsCode());
        String pcJson = json.writeValueAsString(pc);
        if (!pc.passed()) {
            mapper.savePrecheck(id, pcJson);
            audit.record("PROPOSAL_PRECHECK_FAIL", "LINK_PROPOSAL", String.valueOf(id), p.hospCode() + " → "
                    + p.newInsCode() + ": " + pc.checks().stream().filter(c -> !c.passed()).map(Check::detail).toList());
            throw new ProposalException(HttpStatus.UNPROCESSABLE_CONTENT, "승인 전 확인을 통과하지 못했습니다.", pc);
        }
        long userId = me();
        if (Concurrency.updated(() -> mapper.approve(id, userId, pcJson)) != 1) {
            throw new ProposalException(HttpStatus.CONFLICT, "그사이 다른 사람이 결재한 제안입니다.");
        }
        long vid = items.currentVersionId().orElseThrow();
        StdInfo row = pick(stdRows(vid, p.newInsCode()), pc.baseDate());
        mapper.retireLink(p.itemId());
        mapper.insertLink(p.itemId(), vid, p.newInsCode(), row.repCode(), row.itemSeq(), id);
        audit.record("PROPOSAL_APPROVE", "LINK_PROPOSAL", String.valueOf(id), p.hospCode() + ": "
                + (p.oldInsCode() == null ? "(없음)" : p.oldInsCode()) + " → " + p.newInsCode()
                + " (MANUAL, 이전 연결 보존, 제안 " + p.proposedByName() + ")");
        CheckRunResult run = check.run("APPROVE", null);
        if (mfds.hasNotices()) {   // 같은 트랜잭션에서 식약처 공지(EXT-001·002)도 다시 대조해 바로 해소되게
            mfds.rematch();
        }
        return new ApproveResult(id, p.itemId(), p.hospCode(), p.oldInsCode(), p.newInsCode(), run,
                mapper.activeRules(p.itemId()));
    }

    /** REVIEW-006: 200 / 400 사유 없음 / 403 본인 제안 / 404 / 409 이미 결재 */
    @Transactional(noRollbackFor = ProposalException.class)
    public void reject(long id, String reason) {
        ProposalRow p = decidable(id, "PROPOSAL_REJECT");
        String why = text(reason, "반려 사유를 적어 주세요.", "반려 사유");
        if (Concurrency.updated(() -> mapper.reject(id, me(), why)) != 1) {
            throw new ProposalException(HttpStatus.CONFLICT, "그사이 다른 사람이 결재한 제안입니다.");
        }
        audit.record("PROPOSAL_REJECT", "LINK_PROPOSAL", String.valueOf(id),
                p.hospCode() + ": " + p.newInsCode() + " 반려, 사유: " + why);
    }

    /** 승인 전 확인 3가지(현재 판 기준) */
    @Transactional(readOnly = true)
    public Precheck precheck(String code) {
        Long vid = items.currentVersionId().orElse(null);
        LocalDate base = vid == null ? null : items.baseDate(vid);
        boolean nine = code != null && NINE.matcher(code).matches();
        List<StdInfo> rows = nine ? stdRows(vid, code) : List.of();
        List<Check> checks = new ArrayList<>();
        checks.add(new Check("FORMAT", "9자리 숫자", nine, nine ? code : "'" + code + "'은(는) 9자리 숫자가 아닙니다"));
        String inDetail = vid == null ? "현재 표준코드 판이 없습니다"
                : rows.isEmpty() ? base + " 판의 제품코드·대표코드·포장코드 어디에도 없습니다"
                : base + " 판, " + rows.get(0).viaLabel() + " " + rows.size() + "행 · " + new TextFormat().name(rows.get(0).productName())
                        + " (" + rows.get(0).company() + ")";
        checks.add(new Check("IN_VERSION", "현재 판에 있음", !rows.isEmpty(), inDetail));
        checks.add(active(rows, base));
        return new Precheck(base, List.copyOf(checks));
    }

    /**
     * 이전 코드와 새 코드의 성분 비교(참고). 다른 약의 코드를 잘못 넣은 제안을 승인자가 놓치지 않게 한다.
     * 승인 전 확인 3가지처럼 승인을 막지는 않는다(제조사 변경으로 함량·제형이 바뀌는 정상 사례가 있다).
     */
    @Transactional(readOnly = true)
    public Ingredient ingredient(Long versionId, String oldCode, String newCode) {
        if (versionId == null || newCode == null) {
            return new Ingredient("UNKNOWN", null, null, "현재 표준코드 판이 없어 비교할 수 없습니다");
        }
        List<String> nw = mapper.gnlCodes(versionId, newCode);
        if (oldCode == null || oldCode.isBlank()) {
            return new Ingredient("UNKNOWN", null, first(nw), "이전 코드가 없어 비교하지 않습니다. 새 코드의 제품명이 이 약이 맞는지 확인하세요");
        }
        List<String> old = mapper.gnlCodes(versionId, oldCode);
        return compare(old, nw);
    }

    static Ingredient compare(List<String> old, List<String> nw) {
        if (old.isEmpty() || nw.isEmpty()) {
            return new Ingredient("UNKNOWN", first(old), first(nw),
                    (old.isEmpty() ? "이전 코드" : "새 코드") + "의 일반명코드가 현재 판에 없어 비교할 수 없습니다. 제품명을 직접 확인하세요");
        }
        for (String o : old) {
            if (nw.contains(o)) {
                return new Ingredient("SAME", o, o, "일반명코드 " + o + " 같음(성분·함량·제형 같음)");
            }
        }
        for (String o : old) {
            for (String n : nw) {
                if (o.regionMatches(0, n, 0, 4)) {
                    return new Ingredient("FORM", o, n, "성분은 같고 함량·제형이 다릅니다(" + o + " → " + n + "). 규격을 확인하세요");
                }
            }
        }
        return new Ingredient("DIFF", first(old), first(nw),
                "주성분이 다릅니다(" + first(old) + " → " + first(nw) + "). 다른 약의 코드가 아닌지 꼭 확인하세요");
    }

    private static String first(List<String> v) {
        return v.isEmpty() ? null : v.get(0);
    }

    /** 맞는 포장이 모두 허가 취소, 또는 모두 기준일까지 양도양수 종료면 실패(점검 CHK-003·004와 같은 기준) */
    static Check active(List<StdInfo> rows, LocalDate base) {
        String label = "취소·양도양수 종료 아님";
        if (rows.isEmpty()) {
            return new Check("ACTIVE", label, false, "현재 판에 없어 확인할 수 없습니다");
        }
        if (rows.stream().allMatch(r -> r.cancelDate() != null)) {
            LocalDate last = rows.stream().map(StdInfo::cancelDate).max(Comparator.naturalOrder()).orElseThrow();
            return new Check("ACTIVE", label, false, "맞는 포장 " + rows.size() + "개가 모두 허가 취소(마지막 취소일 " + last + ")");
        }
        if (base != null && rows.stream().allMatch(r -> r.transferEndDate() != null && !r.transferEndDate().isAfter(base))) {
            LocalDate last = rows.stream().map(StdInfo::transferEndDate).max(Comparator.naturalOrder()).orElseThrow();
            return new Check("ACTIVE", label, false, "맞는 포장 " + rows.size() + "개가 모두 양도양수로 사용 종료(종료일 " + last + ")");
        }
        long usable = rows.stream().filter(r -> usable(r, base)).count();
        if (usable == 0) {   // 취소와 양도양수 종료가 섞여 남은 포장이 없을 때
            return new Check("ACTIVE", label, false, "맞는 포장 " + rows.size() + "개가 모두 허가 취소 또는 양도양수로 사용 종료");
        }
        return new Check("ACTIVE", label, true, "사용 중인 포장 " + usable + "개 / " + rows.size() + "개");
    }

    private static boolean usable(StdInfo r, LocalDate base) {
        return r.cancelDate() == null && (r.transferEndDate() == null || base == null || r.transferEndDate().isAfter(base));
    }

    /** 새 연결에 적을 대표코드·품목기준코드: 사용 중인 포장을 먼저 */
    private static StdInfo pick(List<StdInfo> rows, LocalDate base) {
        return rows.stream().filter(r -> usable(r, base)).findFirst().orElse(rows.get(0));
    }

    private ProposalRow decidable(long id, String action) {
        ProposalRow p = find(id);
        String login = currentLogin();
        if (login != null && login.equals(p.proposedByLogin())) {
            audit.record("ACCESS_DENIED", "LINK_PROPOSAL", String.valueOf(id),
                    action + ": 본인 제안은 승인·반려할 수 없음(MDC-002)");
            throw new ProposalException(HttpStatus.FORBIDDEN, "본인이 낸 제안은 승인하거나 반려할 수 없습니다. 다른 승인자가 결재합니다.");
        }
        if (!p.pending()) {
            throw new ProposalException(HttpStatus.CONFLICT, "이미 결재한 제안입니다(" + p.statusLabel() + ").");
        }
        return p;
    }

    private ProposalRow find(long id) {
        return mapper.find(id).orElseThrow(() -> new ProposalException(HttpStatus.NOT_FOUND, "그런 제안이 없습니다."));
    }

    private List<StdInfo> stdRows(Long versionId, String code) {
        return versionId == null || code == null ? List.of() : ItemService.cascade(items.stdRows(versionId, code));
    }

    private long me() {
        String login = currentLogin();
        return Optional.ofNullable(login).flatMap(mapper::userId)
                .orElseThrow(() -> new ProposalException(HttpStatus.FORBIDDEN, "로그인한 사용자를 찾을 수 없습니다."));
    }

    private static String text(String raw, String emptyMessage, String what) {
        String t = raw == null ? "" : raw.strip();
        if (t.isEmpty()) {
            throw new ProposalException(HttpStatus.BAD_REQUEST, emptyMessage);
        }
        if (t.length() > MAX_TEXT) {
            throw new ProposalException(HttpStatus.BAD_REQUEST, what + "는 " + MAX_TEXT + "자까지 적을 수 있습니다.");
        }
        return t;
    }

    /** 붙임표·공백을 지운다. 비면 null */
    static String normalizeCode(String raw) {
        if (raw == null) {
            return null;
        }
        String c = raw.replaceAll("[\\s-]", "");
        return c.isEmpty() ? null : c;
    }

    private static String currentLogin() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a == null ? null : a.getName();
    }
}

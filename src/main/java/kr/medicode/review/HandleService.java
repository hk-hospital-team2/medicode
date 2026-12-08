package kr.medicode.review;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.review.HandleViews.HandleResult;
import kr.medicode.review.HandleViews.Target;

/**
 * 점검 결과 처리(MDC-020, CHECK-005 처리·CHECK-006 일괄 처리).
 * <ul>
 *   <li>조치 완료(DONE) 또는 정상(예외, EXCEPT)으로 바꾸고 근거 메모를 꼭 남긴다(없으면 400)</li>
 *   <li>미처리이고 해소되지 않은 대상만 처리한다. 한 건 처리에서 이미 처리·해소된 대상이면 409, 일괄 처리는 건너뛰고 센다</li>
 *   <li>그룹으로 세는 규칙(CHK-005)은 그룹의 미처리 대상을 함께 처리한다(그룹 단위 처리)</li>
 *   <li>처리한 건마다 감사 이력(CHECK_HANDLE)을 남긴다</li>
 * </ul>
 * 처리 상태는 재점검에서 원인 값이 같으면(유지) 그대로, 바뀌거나 해소됐다 다시 나오면(재발) 미처리로 돌아간다(CheckService).
 */
@Service
public class HandleService {

    static final int MAX_NOTE = 500;
    static final int MAX_IDS = 1000;
    private static final Set<String> STATUSES = Set.of("DONE", "EXCEPT");

    private final HandleMapper mapper;
    private final AuditService audit;

    public HandleService(HandleMapper mapper, AuditService audit) {
        this.mapper = mapper;
        this.audit = audit;
    }

    /** CHECK-005 한 건(그룹 규칙이면 그 그룹). 200 / 400 근거 없음 / 404 없음 / 409 이미 처리·해소 */
    @Transactional
    public HandleResult handle(long resultId, String status, String note) {
        String st = checkStatus(status);
        String n = checkNote(note);
        Target t = mapper.find(resultId)
                .orElseThrow(() -> new HandleException(HttpStatus.NOT_FOUND, "그런 검토 대상이 없습니다."));
        if ("RESOLVED".equals(t.runState())) {
            throw new HandleException(HttpStatus.CONFLICT, "이미 해소된 대상입니다. 다시 나오면 재발로 미처리가 됩니다.");
        }
        if (!"OPEN".equals(t.status())) {
            throw new HandleException(HttpStatus.CONFLICT, "이미 처리된 대상입니다(" + label(t.status()) + ").");
        }
        HandleResult r = apply(expand(List.of(t)), st, n, false, 0);
        if (r.handled() == 0) {
            throw new HandleException(HttpStatus.CONFLICT, "그사이 다른 사람이 처리했거나 해소된 대상입니다.");
        }
        return r;
    }

    /** CHECK-006 고른 대상 모두에 같은 처리와 근거. 처리할 수 없는 대상(이미 처리·해소·없음)은 건너뛰고 센다 */
    @Transactional
    public HandleResult handleBulk(List<Long> ids, String status, String note) {
        String st = checkStatus(status);
        String n = checkNote(note);
        List<Long> distinct = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            throw new HandleException(HttpStatus.BAD_REQUEST, "처리할 검토 대상을 고르세요.");
        }
        if (distinct.size() > MAX_IDS) {
            throw new HandleException(HttpStatus.BAD_REQUEST, "한 번에 " + MAX_IDS + "건까지 처리할 수 있습니다.");
        }
        List<Target> found = mapper.findAll(distinct);
        return apply(expand(found), st, n, true, distinct.size() - found.size());
    }

    /**
     * 잘못 처리한 검토 대상을 미처리로 되돌린다(관리자, 사유 필수). 그룹 규칙이면 같은 그룹의 처리된 줄을 함께 되돌린다.
     * 처리 때의 근거·처리자는 감사 이력(CHECK_HANDLE)에 그대로 남고, 되돌린 사실과 사유를 CHECK_REOPEN 으로 더 남긴다.
     * 200 / 400 사유 없음 / 404 없음 / 409 미처리·해소된 대상
     */
    @Transactional
    public HandleResult reopen(long resultId, String reason) {
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) {
            throw new HandleException(HttpStatus.BAD_REQUEST, "되돌리는 사유를 적어 주세요.");
        }
        if (why.length() > MAX_NOTE) {
            throw new HandleException(HttpStatus.BAD_REQUEST, "사유는 " + MAX_NOTE + "자까지 적을 수 있습니다.");
        }
        Target t = mapper.find(resultId)
                .orElseThrow(() -> new HandleException(HttpStatus.NOT_FOUND, "그런 검토 대상이 없습니다."));
        if ("RESOLVED".equals(t.runState())) {
            throw new HandleException(HttpStatus.CONFLICT, "이미 해소된 대상은 되돌릴 수 없습니다. 다시 나오면 재발로 미처리가 됩니다.");
        }
        if ("OPEN".equals(t.status())) {
            throw new HandleException(HttpStatus.CONFLICT, "아직 처리하지 않은 대상입니다.");
        }
        List<Target> targets = t.grouped() ? mapper.group(t.ruleId(), t.groupKey()) : List.of(t);
        List<Long> done = new ArrayList<>();
        for (Target m : targets) {
            if (!"OPEN".equals(m.status()) && mapper.reopen(m.resultId()) == 1) {
                done.add(m.resultId());
                audit.record("CHECK_REOPEN", "CHECK_RESULT", String.valueOf(m.resultId()),
                        m.ruleId() + " " + m.hospCode() + (t.grouped() ? " (그룹 " + t.groupKey() + ")" : "")
                                + " " + label(m.status()) + " → 미처리, 사유: " + why);
            }
        }
        if (done.isEmpty()) {
            throw new HandleException(HttpStatus.CONFLICT, "그사이 상태가 바뀌었습니다. 다시 조회해 주세요.");
        }
        return new HandleResult("OPEN", done.size(), targets.size() - done.size(), List.copyOf(done));
    }

    /** 그룹 규칙의 대상은 같은 그룹의 해소되지 않은 대상 모두로 넓힌다(검토 대상 번호로 중복 제거) */
    private List<Target> expand(List<Target> picked) {
        Map<Long, Target> all = new LinkedHashMap<>();
        for (Target t : picked) {
            if (t.grouped() && !"RESOLVED".equals(t.runState())) {
                mapper.group(t.ruleId(), t.groupKey()).forEach(m -> all.putIfAbsent(m.resultId(), m));
            }
            all.putIfAbsent(t.resultId(), t);
        }
        return List.copyOf(all.values());
    }

    private HandleResult apply(List<Target> targets, String status, String note, boolean bulk, int missing) {
        Long userId = currentLogin() == null ? null : mapper.userId(currentLogin()).orElse(null);
        List<Long> done = new ArrayList<>();
        for (Target t : targets) {
            if (t.handleable() && mapper.handle(t.resultId(), status, note, userId) == 1) {
                done.add(t.resultId());
                audit.record("CHECK_HANDLE", "CHECK_RESULT", String.valueOf(t.resultId()),
                        (bulk ? "일괄 처리 " : "") + t.ruleId() + " " + t.hospCode()
                                + (t.grouped() ? " (그룹 " + t.groupKey() + ")" : "") + " → " + label(status) + ": " + note);
            }
        }
        return new HandleResult(status, done.size(), targets.size() - done.size() + missing, List.copyOf(done));
    }

    private static String checkStatus(String status) {
        if (status == null || !STATUSES.contains(status)) {
            throw new HandleException(HttpStatus.BAD_REQUEST, "처리는 조치 완료(DONE) 또는 정상(예외)(EXCEPT) 중 하나입니다.");
        }
        return status;
    }

    private static String checkNote(String note) {
        String n = note == null ? "" : note.strip();
        if (n.isEmpty()) {
            throw new HandleException(HttpStatus.BAD_REQUEST, "근거 메모를 적어 주세요. 처리에는 근거가 꼭 있어야 합니다.");
        }
        if (n.length() > MAX_NOTE) {
            throw new HandleException(HttpStatus.BAD_REQUEST, "근거 메모는 " + MAX_NOTE + "자까지 적을 수 있습니다.");
        }
        return n;
    }

    static String label(String status) {
        return switch (status) {
            case "OPEN" -> "미처리";
            case "DONE" -> "조치 완료";
            case "EXCEPT" -> "정상(예외)";
            default -> status;
        };
    }

    private static String currentLogin() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a == null ? null : a.getName();
    }
}

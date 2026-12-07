package kr.medicode.audit;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 이력·작업 기록 조회(SCR-10, MDC-022). 조회만 한다. 수정·삭제는 어디에도 없다(DB 트리거도 막는다). */
@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    public static final int PAGE_SIZE = 100;
    public static final int JOB_ROWS = 50;

    private final AuditQueryMapper mapper;

    public AuditQueryService(AuditQueryMapper mapper) {
        this.mapper = mapper;
    }

    /** 빈 칸은 조건에서 뺀다. 끝 날짜가 시작보다 앞이면 둘을 바꾼다 */
    public static AuditViews.LogFilter filter(String user, String action, LocalDate from, LocalDate to, String target) {
        if (from != null && to != null && to.isBefore(from)) {
            LocalDate t = from;
            from = to;
            to = t;
        }
        return new AuditViews.LogFilter(blank(user), blank(action), from, to, blank(target));
    }

    public AuditViews.LogPage logs(AuditViews.LogFilter filter, int page) {
        long total = mapper.countLogs(filter);
        int pages = (int) Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int p = Math.min(Math.max(1, page), pages);
        return new AuditViews.LogPage(filter, mapper.logs(filter, (p - 1) * PAGE_SIZE, PAGE_SIZE), total, p, PAGE_SIZE);
    }

    public List<String> actions() {
        return mapper.actions();
    }

    public List<AuditViews.JobRow> jobs() {
        return mapper.jobs(JOB_ROWS);
    }

    private static String blank(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.strip();
        return t.length() > 100 ? t.substring(0, 100) : t;
    }
}

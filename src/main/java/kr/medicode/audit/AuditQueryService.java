package kr.medicode.audit;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.stdcode.StdLoadService;

/** 이력·작업 기록 조회(SCR-10, MDC-022). 조회만 한다. 수정·삭제는 어디에도 없다(DB 트리거도 막는다). */
@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    public static final int PAGE_SIZE = 100;
    public static final int JOB_ROWS = 50;

    private final AuditQueryMapper mapper;
    private final StdLoadService stdLoad;

    public AuditQueryService(AuditQueryMapper mapper, StdLoadService stdLoad) {
        this.mapper = mapper;
        this.stdLoad = stdLoad;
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
        // LIKE 특수문자(\ % _)는 글자 그대로 찾는다. 화면에는 넣은 값 그대로 보인다
        AuditViews.LogFilter sql = new AuditViews.LogFilter(escapeLike(filter.user()), filter.action(), filter.from(),
                filter.to(), escapeLike(filter.target()));
        long total = mapper.countLogs(sql);
        int pages = (int) Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int p = Math.min(Math.max(1, page), pages);
        return new AuditViews.LogPage(filter, mapper.logs(sql, (p - 1) * PAGE_SIZE, PAGE_SIZE), total, p, PAGE_SIZE);
    }

    public List<String> actions() {
        return mapper.actions();
    }

    public List<AuditViews.JobRow> jobs() {
        // 끝나지 않은 표준코드 적재인데 지금 돌고 있지 않으면 앱이 멈춘 것: '중단'으로 보이고 [다시 실행]을 연다
        return mapper.jobs(JOB_ROWS).stream()
                .map(j -> "STD_LOAD".equals(j.kind()) && j.ok() == null && j.rerunRef() != null
                        && !stdLoad.isLoading(j.rerunRef()) ? j.interrupted() : j)
                .toList();
    }

    static String escapeLike(String q) {
        return q == null ? null : q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String blank(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.strip();
        return t.length() > 100 ? t.substring(0, 100) : t;
    }
}

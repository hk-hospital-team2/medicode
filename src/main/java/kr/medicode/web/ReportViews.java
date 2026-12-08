package kr.medicode.web;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** 부서장·약사위원회 보고용 1쪽 요약(GET /reports/summary)에 쓰는 줄들. 모두 SQL로 센 값이다. */
public final class ReportViews {

    private ReportViews() {
    }

    /** 이번 주(월요일 0시부터) 감사 이력에 남은 건수: 점검 결과 처리, 연결 변경 제안, 승인, 반려 */
    public record WeekCounts(int handled, int proposed, int approved, int rejected) {
    }

    /** 우선 검토 미처리 한 줄과 처음 걸린 시각 */
    public record Aging(String ruleId, long itemId, String hospCode, String ingredient, LocalDateTime firstSeenAt) {

        /** 처음 걸린 날부터 오늘까지 며칠째 */
        public long days() {
            return ChronoUnit.DAYS.between(firstSeenAt.toLocalDate(), LocalDate.now());
        }
    }
}

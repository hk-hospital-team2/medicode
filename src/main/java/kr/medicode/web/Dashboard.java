package kr.medicode.web;

import java.util.List;

/**
 * 대시보드 한 화면 분량(MDC-024, DASH-002).
 *
 * @param problemCount 미처리 검토 대상 = 대시보드에 넣는 규칙(CHK-012 제외)의 미처리 합계, CHK-005는 그룹 수
 * @param latestRun    최근 재점검(없으면 null)
 * @param std          현재 표준코드 판(없으면 null)
 * @param mfdsAlerts   식약처 공지에 걸린 원내 품목, 공지 일자가 최근인 것부터 최대 {@link DashboardService#MFDS_ALERTS}개(MDC-027 ③)
 * @param mfdsItems    식약처 공지에 걸린 원내 품목 수(해소되지 않은 EXT-001·002)
 */
public record Dashboard(DashboardCards cards, int problemCount, List<RuleCard> rules, LatestRun latestRun,
                        StdSummary std, List<MfdsAlert> mfdsAlerts, int mfdsItems) {
}

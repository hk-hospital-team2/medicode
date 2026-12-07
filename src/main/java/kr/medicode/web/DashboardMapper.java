package kr.medicode.web;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 대시보드 집계(MDC-024). SQL은 mapper/web/DashboardMapper.xml. */
@Mapper
public interface DashboardMapper {

    DashboardCards cards();

    List<RuleCard> ruleCards();

    Optional<LatestRun> latestRun();

    Optional<StdSummary> stdSummary();

    List<MfdsAlert> mfdsAlerts(@Param("limit") int limit);

    int mfdsItems();

    /** since 이후 감사 이력에 남은 처리·제안·승인·반려 건수(부서 보고용 요약) */
    ReportViews.WeekCounts weekCounts(@Param("since") java.time.LocalDateTime since);

    /** 우선 검토 미처리 중 처음 걸린 날이 이른 것부터 limit 개 */
    List<ReportViews.Aging> oldestUrgent(@Param("limit") int limit);
}

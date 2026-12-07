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
}

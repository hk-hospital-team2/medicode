package kr.medicode.web;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 대시보드 숫자를 한 번에 모은다(MDC-024). 읽기만 한다. */
@Service
public class DashboardService {

    /** 대시보드에 보이는 식약처 공지 품목 수. 나머지는 점검 결과 EXT 탭에서 */
    public static final int MFDS_ALERTS = 10;

    private final DashboardMapper mapper;

    public DashboardService(DashboardMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Dashboard summary() {
        List<RuleCard> rules = mapper.ruleCards();
        int problems = rules.stream().filter(RuleCard::countsInDashboard).mapToInt(RuleCard::openCount).sum();
        return new Dashboard(mapper.cards(), problems, rules, mapper.latestRun().orElse(null),
                mapper.stdSummary().orElse(null), mapper.mfdsAlerts(MFDS_ALERTS), mapper.mfdsItems());
    }
}

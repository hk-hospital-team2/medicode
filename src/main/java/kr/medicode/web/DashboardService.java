package kr.medicode.web;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 대시보드 숫자를 한 번에 모은다(MDC-024). 읽기만 한다. */
@Service
public class DashboardService {

    private final DashboardMapper mapper;

    public DashboardService(DashboardMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Dashboard summary() {
        List<RuleCard> rules = mapper.ruleCards();
        int problems = rules.stream().filter(RuleCard::countsInDashboard).mapToInt(RuleCard::openCount).sum();
        return new Dashboard(mapper.cards(), problems, rules, mapper.latestRun().orElse(null),
                mapper.stdSummary().orElse(null));
    }
}

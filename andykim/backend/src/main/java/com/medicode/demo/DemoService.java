package com.medicode.demo;

import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.bid.BidMapper;
import com.medicode.check.CheckModels.CheckRun;
import com.medicode.check.CheckService;
import com.medicode.common.BusinessException;
import com.medicode.demo.DemoScenarios.Scenario;
import com.medicode.stdcode.StdMapper;
import com.medicode.stdcode.StdModels.StdVersion;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 화면 시연용 가상 품목 넣기·빼기 (MDC-013 CHK-002 · MDC-018 CHK-010).
 * 일산 데이터에는 두 규칙에 걸리는 품목이 없어, 정답을 심은 가상 품목을 병원 목록에 잠시 넣어 점검 작업 화면에서 보여 준다.
 * 가상 품목은 demo = 1 · 원내코드 ZDEMO-로 구분하고 화면에 '시연용 데이터'로 표시한다 (MDC-028 ⑥).
 */
@Service
public class DemoService {

    private final DemoScenarios scenarios;
    private final BidMapper bids;
    private final StdMapper std;
    private final CheckService checks;
    private final DemoResultMapper results;
    private final AuditService audit;

    public DemoService(DemoScenarios scenarios, BidMapper bids, StdMapper std, CheckService checks, DemoResultMapper results,
                       AuditService audit) {
        this.scenarios = scenarios;
        this.bids = bids;
        this.std = std;
        this.checks = checks;
        this.results = results;
        this.audit = audit;
    }

    public int count() {
        return bids.demoCount();
    }

    @Transactional
    public String insert(AppUser user) {
        if (bids.demoCount() > 0) {
            throw new BusinessException("시연용 가상 품목이 이미 들어 있습니다. 먼저 빼고 다시 넣으세요.");
        }
        StdVersion v = std.current();
        Integer year = bids.latestYear();
        if (v == null || year == null) {
            throw new BusinessException("표준코드와 공고를 먼저 적재해야 합니다.");
        }
        List<Scenario> screen = scenarios.build(v.versionId, year).stream().filter(Scenario::screen).toList();
        screen.forEach(s -> bids.insertItem(s.item()));
        String codes = String.join(", ", screen.stream().map(Scenario::code).toList());
        audit.log(user, "시연용 가상 품목 넣기", "CHK-002·CHK-010", screen.size() + "개 (" + codes + ")");
        CheckRun run = checks.recheck("시연용 가상 품목 넣기", user);
        return "시연용 가상 품목 " + screen.size() + "개를 넣고 재점검했습니다 (신규 " + run.cntNew + "). "
            + "점검 작업에서 CHK-002·CHK-010을 확인하세요.";
    }

    @Transactional
    public String remove(AppUser user) {
        int n = bids.clearDemoItems();
        if (n == 0) {
            throw new BusinessException("들어 있는 시연용 가상 품목이 없습니다.");
        }
        results.deleteResults();
        results.deleteOverrides();
        results.deleteProposals();
        audit.log(user, "시연용 가상 품목 빼기", "CHK-002·CHK-010", n + "개");
        checks.recheck("시연용 가상 품목 빼기", user);
        return "시연용 가상 품목 " + n + "개를 뺐습니다. 가상 품목의 점검 결과·제안도 함께 지웠습니다 (감사 이력은 남습니다).";
    }

    /** 가상 품목의 점검 결과·연결 변경 제안은 실제 업무 기록이 아니므로 뺄 때 함께 지운다 (감사 이력은 남는다). */
    @Mapper
    public interface DemoResultMapper {
        @Delete("DELETE FROM check_result WHERE hosp_code LIKE 'ZDEMO-%'")
        void deleteResults();

        @Delete("DELETE FROM link_override WHERE hosp_code LIKE 'ZDEMO-%'")
        void deleteOverrides();

        @Delete("DELETE FROM link_proposal WHERE hosp_code LIKE 'ZDEMO-%'")
        void deleteProposals();
    }
}

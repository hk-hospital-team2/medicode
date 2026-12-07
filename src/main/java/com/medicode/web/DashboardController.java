package com.medicode.web;

import com.medicode.approval.ProposalService;
import com.medicode.auth.CurrentUser;
import com.medicode.bid.BidMapper;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels;
import com.medicode.check.CheckModels.CheckRun;
import com.medicode.check.CheckModels.RuleStat;
import com.medicode.check.CheckService;
import com.medicode.job.JobService;
import com.medicode.mfds.MfdsService;
import com.medicode.stdcode.StdService;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 대시보드: 핵심 숫자 5개 · 최근 재점검 결과 · 규칙별 현황 · 기준정보 변경 · 목록 구성. */
@Controller
public class DashboardController {

    private final CheckService checkService;
    private final CheckMapper checks;
    private final BidMapper bids;
    private final ProposalService proposals;
    private final StdService std;
    private final MfdsService mfds;
    private final JobService jobs;
    private final CurrentUser currentUser;

    public DashboardController(CheckService checkService, CheckMapper checks, BidMapper bids, ProposalService proposals,
                               StdService std, MfdsService mfds, JobService jobs, CurrentUser currentUser) {
        this.checkService = checkService;
        this.checks = checks;
        this.bids = bids;
        this.proposals = proposals;
        this.std = std;
        this.mfds = mfds;
        this.jobs = jobs;
        this.currentUser = currentUser;
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        int items = bids.itemCount();
        int linked = checks.linkedCount();
        Map<String, RuleStat> stats = checkService.ruleStats();
        model.addAttribute("page", "dashboard");
        model.addAttribute("items", items);
        model.addAttribute("linked", linked);
        model.addAttribute("linkRate", items == 0 ? "-" : String.format("%.1f%%", linked * 100.0 / items));
        model.addAttribute("beforeNotice", checks.beforeNoticeCount());
        model.addAttribute("cancelBefore", checks.cancelBeforeCount());
        model.addAttribute("transferBefore", checks.transferBeforeCount());
        model.addAttribute("open", checkService.openProblems());
        model.addAttribute("dupOpenGroups", stats.get("CHK-005").openGroups);
        model.addAttribute("pending", proposals.pendingCount());
        model.addAttribute("rules", CheckModels.RULES);
        model.addAttribute("stats", stats);
        CheckRun run = checks.lastRun();
        model.addAttribute("run", run);
        model.addAttribute("runItems", run == null ? List.of() : checks.runItems(run.runId, 10));
        model.addAttribute("compare", std.latestCompare());
        model.addAttribute("notices", bids.notices());
        model.addAttribute("mfdsLast", jobs.last(JobService.MFDS));
        model.addAttribute("mfdsLastOk", jobs.lastSuccess(JobService.MFDS));
        model.addAttribute("mfdsActive", stats.get("MFDS").total);
        return "dashboard";
    }

    @PostMapping("/recheck")
    public String recheck(RedirectAttributes ra) {
        return ViewSupport.run(ra, "/dashboard", () -> {
            var user = currentUser.requireProcessor();
            CheckRun r = checkService.recheck("수동 실행", user);
            return r == null ? "점검할 자료가 아직 없습니다." : "재점검: 신규 " + r.cntNew + " · 유지 " + r.cntKeep + " · 재발 " + r.cntReopen + " · 해소 " + r.cntResolved;
        });
    }
}

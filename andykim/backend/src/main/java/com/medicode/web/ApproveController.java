package com.medicode.web;

import com.medicode.approval.ProposalMapper.Proposal;
import com.medicode.approval.ProposalService;
import com.medicode.auth.CurrentUser;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels.CheckRun;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 승인함: 제안 목록 + 오른쪽 결재 양식. 본인 제안은 승인·반려 불가. */
@Controller
public class ApproveController {

    private final ProposalService proposals;
    private final CheckMapper checks;
    private final CurrentUser currentUser;

    public ApproveController(ProposalService proposals, CheckMapper checks, CurrentUser currentUser) {
        this.proposals = proposals;
        this.checks = checks;
        this.currentUser = currentUser;
    }

    @GetMapping("/approve")
    public String approve(@RequestParam(defaultValue = "승인 대기") String st, @RequestParam(required = false) Long sel, Model model) {
        List<Proposal> list = proposals.list(st);
        if (sel == null && !list.isEmpty()) {
            sel = list.get(0).proposalId;
        }
        model.addAttribute("page", "approve");
        model.addAttribute("list", list);
        model.addAttribute("st", st);
        model.addAttribute("sel", sel);
        if (sel != null) {
            Proposal p = proposals.find(sel);
            if (p != null) {
                model.addAttribute("p", p);
                model.addAttribute("ck", proposals.check(p));
                model.addAttribute("link", checks.link(p.hospCode));
            }
        }
        return "approve";
    }

    @PostMapping("/approve/{id}")
    public String decide(@PathVariable long id, @RequestParam String action, @RequestParam(defaultValue = "") String opinion,
                         RedirectAttributes ra) {
        return ViewSupport.run(ra, "/approve?st=&sel=" + id, () -> {
            boolean ok = "approve".equals(action);
            CheckRun run = proposals.decide(id, ok, opinion, currentUser.require());
            if (!ok) {
                return "반려했습니다. 품목은 미처리로 남습니다.";
            }
            return run == null ? "승인했습니다." : "승인했습니다. 현재 연결을 바꾸고 재점검했습니다 (해소 " + run.cntResolved + "건).";
        });
    }
}

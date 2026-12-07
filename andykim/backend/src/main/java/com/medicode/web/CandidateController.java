package com.medicode.web;

import com.medicode.approval.ProposalMapper;
import com.medicode.link.CandidateService;
import com.medicode.link.CandidateService.Unlinked;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 미연결 품목 후보 제시 (MDC-011). 후보를 고르면 연결 변경 제안(/work/propose)으로 승인함에 간다. */
@Controller
public class CandidateController {

    private final CandidateService candidates;
    private final ProposalMapper proposals;

    public CandidateController(CandidateService candidates, ProposalMapper proposals) {
        this.candidates = candidates;
        this.proposals = proposals;
    }

    @GetMapping("/candidates")
    public String list(@RequestParam(required = false) String sel, Model model) {
        List<Unlinked> rows = candidates.unlinked();
        if ((sel == null || sel.isBlank()) && !rows.isEmpty()) {
            sel = rows.get(0).item().hospCode;
        }
        final String s = sel;
        Unlinked cur = rows.stream().filter(u -> u.item().hospCode.equals(s)).findFirst().orElse(null);
        model.addAttribute("page", "candidates");
        model.addAttribute("rows", rows);
        model.addAttribute("sel", sel);
        model.addAttribute("cur", cur);
        model.addAttribute("pending", cur != null && proposals.pendingOf(cur.item().hospCode) > 0);
        model.addAttribute("back", "/candidates?sel=" + MasterController.enc(sel == null ? "" : sel));
        return "candidates";
    }
}

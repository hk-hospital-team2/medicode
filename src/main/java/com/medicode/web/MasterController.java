package com.medicode.web;

import com.medicode.approval.ProposalService;
import com.medicode.auth.CurrentUser;
import com.medicode.bid.BidMapper;
import com.medicode.bid.BidService;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels;
import com.medicode.check.CheckModels.MasterRow;
import com.medicode.mfds.MfdsService;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 품목 마스터: 1,859개 검색·필터 · 병원 정보와 공식 정보 비교 · 연결 변경 제안. */
@Controller
public class MasterController {

    static final int PER_PAGE = 100;

    private final CheckMapper checks;
    private final BidMapper bids;
    private final BidService bidService;
    private final ProposalService proposals;
    private final MfdsService mfds;
    private final CurrentUser currentUser;

    public MasterController(CheckMapper checks, BidMapper bids, BidService bidService, ProposalService proposals,
                            MfdsService mfds, CurrentUser currentUser) {
        this.checks = checks;
        this.bids = bids;
        this.bidService = bidService;
        this.proposals = proposals;
        this.mfds = mfds;
        this.currentUser = currentUser;
    }

    @GetMapping("/master")
    public String master(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String iss,
                         @RequestParam(defaultValue = "") String ln, @RequestParam(defaultValue = "") String g,
                         @RequestParam(defaultValue = "false") boolean tj, @RequestParam(defaultValue = "0") int page,
                         @RequestParam(required = false) String sel, Model model) {
        int total = checks.masterCount(q, iss, ln, g, tj);
        int maxPage = Math.max(0, (total - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, maxPage));
        List<MasterRow> rows = checks.masterSearch(q, iss, ln, g, tj, page * PER_PAGE, PER_PAGE);
        if ((sel == null || sel.isBlank()) && !rows.isEmpty()) {
            sel = rows.get(0).hospCode;
        }
        model.addAttribute("page", "master");
        model.addAttribute("rows", rows);
        model.addAttribute("total", total);
        model.addAttribute("pageNo", page);
        model.addAttribute("maxPage", maxPage);
        model.addAttribute("perPage", PER_PAGE);
        model.addAttribute("rangeEnd", Math.min(total, (page + 1) * PER_PAGE));
        model.addAttribute("q", q);
        model.addAttribute("iss", iss);
        model.addAttribute("ln", ln);
        model.addAttribute("g", g);
        model.addAttribute("tj", tj);
        model.addAttribute("sel", sel);
        model.addAttribute("rules", CheckModels.RULES);
        model.addAttribute("groups", checks.groupNames());
        if (sel != null) {
            model.addAttribute("item", bids.item(sel));
            model.addAttribute("link", checks.link(sel));
            model.addAttribute("itemResults", checks.resultsOf(sel));
            model.addAttribute("override", checks.override(sel));
            model.addAttribute("bidRows", bidService.rowsOfCode(sel));
            model.addAttribute("mfdsMatches", mfds.matchesOf(sel));
        }
        String query = "q=" + enc(q) + "&iss=" + enc(iss) + "&ln=" + enc(ln) + "&g=" + enc(g) + "&tj=" + tj;
        model.addAttribute("query", query);
        model.addAttribute("back", "/master?" + query + "&page=" + page + (sel == null ? "" : "&sel=" + enc(sel)));
        return "master";
    }

    @PostMapping("/master/propose")
    public String propose(@RequestParam String code, @RequestParam(defaultValue = "") String toCode,
                          @RequestParam(defaultValue = "") String reason, @RequestParam String back, RedirectAttributes ra) {
        return ViewSupport.run(ra, back, () -> {
            proposals.propose(code, toCode, reason, currentUser.require());
            return "승인함으로 보냈습니다.";
        });
    }

    static String enc(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }
}

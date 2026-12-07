package com.medicode.web;

import com.medicode.approval.ProposalService;
import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.auth.CurrentUser;
import com.medicode.bid.BidMapper;
import com.medicode.check.CheckService;
import com.medicode.common.BusinessException;
import com.medicode.link.CandidateService;
import com.medicode.maker.MakerService;
import com.medicode.stdcode.StdModels.StdVersion;
import com.medicode.stdcode.StdService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 모든 화면에 공통으로 넣는 값: 로그인 사용자 · 메뉴 숫자 · 기준일. */
@ControllerAdvice(basePackages = "com.medicode.web")
public class ViewSupport {

    private final CurrentUser currentUser;
    private final CheckService checks;
    private final ProposalService proposals;
    private final BidMapper bids;
    private final MakerService maker;
    private final AuditService audit;
    private final StdService std;
    private final CandidateService candidates;

    public ViewSupport(CurrentUser currentUser, CheckService checks, ProposalService proposals, BidMapper bids,
                       MakerService maker, AuditService audit, StdService std, CandidateService candidates) {
        this.currentUser = currentUser;
        this.checks = checks;
        this.proposals = proposals;
        this.bids = bids;
        this.maker = maker;
        this.audit = audit;
        this.std = std;
        this.candidates = candidates;
    }

    @ModelAttribute
    public void common(Model model, HttpServletRequest req) {
        if (req.getRequestURI().startsWith("/login")) {
            return;
        }
        AppUser me = currentUser.get();
        if (me == null) {
            return;
        }
        model.addAttribute("me", me);
        Map<String, Integer> nav = new LinkedHashMap<>();
        nav.put("work", checks.openProblems());
        nav.put("master", bids.itemCount());
        nav.put("approve", proposals.pendingCount());
        nav.put("notices", bids.notices().size());
        nav.put("maker", maker.count());
        nav.put("audit", audit.count());
        nav.put("demo", bids.demoCount());
        nav.put("unlinked", candidates.count());
        model.addAttribute("nav", nav);
        StdVersion v = std.current();
        model.addAttribute("refDate", v == null ? null : v.baseDate);
        model.addAttribute("itemYear", bids.latestYear());
        model.addAttribute("today", LocalDate.now());
    }

    /** POST 처리 공통: 업무 오류는 화면 상단 알림으로 돌려준다. */
    public static String run(RedirectAttributes ra, String redirect, Supplier<String> action) {
        try {
            String msg = action.get();
            if (msg != null) {
                ra.addFlashAttribute("toast", msg);
            }
        } catch (BusinessException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:" + redirect;
    }
}

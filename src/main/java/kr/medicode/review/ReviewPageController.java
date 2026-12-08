package kr.medicode.review;

import java.util.List;
import java.util.Set;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.medicode.item.ItemViews;
import kr.medicode.common.Concurrency;

/**
 * 연결 변경 제안 폼(품목 상세 연결 탭, SCR-06)과 승인함(SCR-08, REVIEW-002).
 * 승인함은 승인자·관리자만. 본인 제안은 버튼 없이 보여 주고, 서버도 403으로 막는다.
 */
@Controller
public class ReviewPageController {

    private static final Set<String> FILTERS = Set.of("PENDING", "APPROVED", "REJECTED", "ALL");

    private final ProposalService service;

    public ReviewPageController(ProposalService service) {
        this.service = service;
    }

    static boolean decider(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_APPROVER".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /** 품목 상세 연결 탭의 [연결 변경 제안] → 그 품목 연결 탭으로 돌아간다 */
    @PostMapping("/proposals")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String create(@RequestParam(required = false) Long itemId, @RequestParam(required = false) String newInsCode,
                         @RequestParam(required = false) String reason,
                         @RequestParam(required = false) Long sourceResultId,
                         @RequestParam(required = false) String q, @RequestParam(required = false) String back,
                         @RequestParam(required = false) String ret, RedirectAttributes ra) {
        String backRule = back != null && back.matches("(CHK|EXT)-\\d{3}") ? back : null;
        try {
            long id = service.create(itemId, newInsCode, reason, sourceResultId);
            ra.addFlashAttribute("proposed", id);
            ra.addFlashAttribute("backRule", backRule);
        } catch (ProposalException e) {
            ra.addFlashAttribute("proposalError", e.getMessage());
            ra.addFlashAttribute("draftCode", newInsCode);
            ra.addFlashAttribute("draftReason", reason);
            ra.addFlashAttribute("draftFrom", sourceResultId);
            if (backRule != null) {
                ra.addAttribute("back", backRule);
            }
        }
        String to = ItemViews.ItemFilter.back(ret);   // 보던 거르기·쪽·품목·연결 탭 그대로
        if (to != null) {
            return "redirect:" + to;
        }
        if (q != null && !q.isBlank()) {
            ra.addAttribute("q", q);
        }
        if (itemId != null) {
            ra.addAttribute("id", itemId);
        }
        ra.addAttribute("tab", "link");
        return "redirect:/items";
    }

    @GetMapping("/approvals")
    @PreAuthorize("hasAnyRole('APPROVER','ADMIN')")
    public String approvals(@RequestParam(required = false) String status, @RequestParam(required = false) Long id,
                            Model model) {
        String f = status != null && FILTERS.contains(status) ? status : "PENDING";
        List<ProposalViews.ProposalRow> rows = service.list("ALL".equals(f) ? null : f);
        model.addAttribute("status", f);
        model.addAttribute("rows", rows);
        model.addAttribute("pendingCount", "PENDING".equals(f) ? rows.size() : service.list("PENDING").size());
        if (id != null) {
            try {
                model.addAttribute("detail", service.detail(id, true));
            } catch (ProposalException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return "review/approvals";
    }

    @PostMapping("/approvals/{id}/approve")
    @PreAuthorize("hasAnyRole('APPROVER','ADMIN')")
    public String approve(@PathVariable long id, @RequestParam(required = false) String status, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("approved", Concurrency.retry(() -> service.approve(id)));
        } catch (ProposalException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return back(id, status, ra);
    }

    @PostMapping("/approvals/{id}/reject")
    @PreAuthorize("hasAnyRole('APPROVER','ADMIN')")
    public String reject(@PathVariable long id, @RequestParam(required = false) String reason,
                         @RequestParam(required = false) String status, RedirectAttributes ra) {
        try {
            service.reject(id, reason);
            ra.addFlashAttribute("rejected", id);
        } catch (ProposalException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("draftReject", reason);
        }
        return back(id, status, ra);
    }

    private static String back(long id, String status, RedirectAttributes ra) {
        ra.addAttribute("id", id);
        if (status != null && FILTERS.contains(status)) {
            ra.addAttribute("status", status);
        }
        return "redirect:/approvals";
    }
}

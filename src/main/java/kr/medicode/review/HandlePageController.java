package kr.medicode.review;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.medicode.common.Concurrency;

/**
 * 점검 결과 화면(SCR-07)의 [처리] 폼. 고른 대상(한 건이든 여러 건이든)을 같은 처리·근거로 바꾸고,
 * 보던 규칙 탭과 거르기 그대로 돌아간다. 담당자·관리자만(승인자는 보기만).
 */
@Controller
public class HandlePageController {

    private final HandleService service;

    public HandlePageController(HandleService service) {
        this.service = service;
    }

    @PostMapping("/checks/handle")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String handle(@RequestParam(required = false) List<Long> ids, @RequestParam(required = false) String status,
                         @RequestParam(required = false) String note, @RequestParam(required = false) String rule,
                         @RequestParam(required = false) String filterStatus,
                         @RequestParam(defaultValue = "false") boolean urgent,
                         @RequestParam(defaultValue = "false") boolean all,
                         @RequestParam(defaultValue = "false") boolean oldest,
                         @RequestParam(defaultValue = "1") int page,
                         @RequestParam(required = false) String q, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("handled", Concurrency.retry(() -> service.handleBulk(ids, status, note)));
        } catch (HandleException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("draftStatus", status);
            ra.addFlashAttribute("draftNote", note);
            ra.addFlashAttribute("draftIds", ids == null ? List.of() : ids);
        }
        if (rule != null && !rule.isBlank()) {
            ra.addAttribute("rule", rule);
        }
        if (filterStatus != null && !filterStatus.isBlank()) {
            ra.addAttribute("status", filterStatus);
        }
        if (urgent) {
            ra.addAttribute("urgent", true);
        }
        if (all) {
            ra.addAttribute("all", true);
        }
        if (oldest) {
            ra.addAttribute("oldest", true);
        }
        if (q != null && !q.isBlank()) {
            ra.addAttribute("q", q);
        }
        if (page > 1) {   // 보던 쪽으로(넘치면 /checks 가 마지막 쪽으로 맞춘다)
            ra.addAttribute("page", page);
        }
        return "redirect:/checks";
    }
}

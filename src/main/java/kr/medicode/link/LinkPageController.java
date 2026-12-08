package kr.medicode.link;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 자동 연결 현황 화면(SCR-06 연결, LINK-001). 방식별 품목 수, '확인 필요'(업체명 다름·비교 불가)와 '연결 없음' 목록.
 * 보기는 모든 역할, [자동 연결] 실행은 담당자·관리자.
 */
@Controller
public class LinkPageController {

    private final LinkAutoService service;

    private final CandidateService candidates;

    public LinkPageController(LinkAutoService service, CandidateService candidates) {
        this.service = service;
        this.candidates = candidates;
    }

    @GetMapping("/links")
    public String page(Model model) {
        model.addAttribute("summary", service.summary());
        model.addAttribute("checks", service.packChecks());
        model.addAttribute("nones", service.noneItems());
        model.addAttribute("candidates", candidates.unlinked().stream()
                .collect(java.util.stream.Collectors.toMap(u -> u.item().itemId(), u -> u)));
        return "link/links";
    }

    @PostMapping("/links/auto")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String run(RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("ran", service.run(null));
        } catch (LinkException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/links";
    }
}

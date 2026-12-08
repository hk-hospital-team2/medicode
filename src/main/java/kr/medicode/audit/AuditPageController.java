package kr.medicode.audit;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import kr.medicode.stdcode.StdLoadService;

/**
 * 이력·작업 기록 화면(SCR-10, HIST-001). 모든 역할이 감사 이력을 조회하고, 작업 기록은 관리자에게만 보인다.
 */
@Controller
public class AuditPageController {

    private final AuditQueryService service;
    private final StdLoadService stdLoad;

    public AuditPageController(AuditQueryService service, StdLoadService stdLoad) {
        this.service = service;
        this.stdLoad = stdLoad;
    }

    @GetMapping("/history")
    public String history(@RequestParam(required = false) String user,
                          @RequestParam(required = false) String action,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                          @RequestParam(required = false) String target,
                          @RequestParam(defaultValue = "1") int page,
                          Authentication auth, Model model) {
        AuditViews.LogFilter f = AuditQueryService.filter(user, action, from, to, target);
        model.addAttribute("result", service.logs(f, page));
        model.addAttribute("f", f);
        model.addAttribute("actions", service.actions());
        model.addAttribute("actionLabels", AuditViews.ACTIONS);
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (admin) {
            model.addAttribute("jobs", service.jobs().stream()
                    .map(j -> "STD_LOAD".equals(j.kind()) && j.ok() == null && j.rerunRef() != null
                            && !stdLoad.isLoading(j.rerunRef()) ? j.interrupted() : j)
                    .toList());
        }
        return "audit/history";
    }
}

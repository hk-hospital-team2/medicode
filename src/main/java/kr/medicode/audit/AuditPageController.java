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
 * 이력·작업 기록 화면(SCR-10, HIST-001). 모든 역할이 감사 이력을 조회하고, 접속 IP와 작업 기록은 관리자에게만 보인다.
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
        boolean admin = hasRole(auth, "ROLE_ADMIN");
        AuditViews.LogPage result = service.logs(f, page);
        model.addAttribute("result", admin ? result : result.withoutIp());
        model.addAttribute("f", f);
        model.addAttribute("actions", service.actions());
        model.addAttribute("actionLabels", AuditViews.ACTIONS);
        // 대상 링크는 볼 수 있는 화면에만 건다(승인함은 승인자·관리자, 판 관리는 관리자)
        model.addAttribute("canDecide", admin || hasRole(auth, "ROLE_APPROVER"));
        model.addAttribute("isAdmin", admin);
        if (admin) {
            model.addAttribute("jobs", service.jobs().stream()
                    .map(j -> "STD_LOAD".equals(j.kind()) && j.ok() == null && j.rerunRef() != null
                            && !stdLoad.isLoading(j.rerunRef()) ? j.interrupted() : j)
                    .toList());
        }
        return "audit/history";
    }

    static boolean hasRole(Authentication auth, String role) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }
}

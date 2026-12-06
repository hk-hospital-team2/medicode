package kr.medicode.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/** 대시보드 화면과 집계 API(MDC-024, SCR-02, DASH-001·002). 로그인한 사람 모두 본다. */
@Controller
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    /** DASH-001 */
    @GetMapping("/")
    public String page(Model model) {
        model.addAttribute("d", service.summary());
        return "dashboard";
    }

    /** DASH-002 */
    @GetMapping("/api/dashboard")
    @ResponseBody
    public Dashboard summary() {
        return service.summary();
    }
}

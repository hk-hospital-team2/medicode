package kr.medicode.check;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 점검 결과 화면(SCR-07). 규칙 탭, 검토 대상 목록(CHK-004는 후속 코드와 근거, CHK-005는 같은 코드끼리 묶음).
 * 보기는 모든 역할, [다시 점검]은 담당자·관리자. 처리(조치 완료·정상 예외)는 MDC-020 화면에서 한다.
 */
@Controller
public class CheckPageController {

    private final CheckService service;

    public CheckPageController(CheckService service) {
        this.service = service;
    }

    @GetMapping("/checks")
    public String page(@RequestParam(required = false) String rule, @RequestParam(defaultValue = "false") boolean all,
                       Model model) {
        List<CheckViews.RuleTab> tabs = service.tabs();
        String selected = tabs.stream().map(CheckViews.RuleTab::ruleId).filter(id -> id.equals(rule)).findFirst()
                .orElse(tabs.isEmpty() ? null : tabs.get(0).ruleId());
        model.addAttribute("tabs", tabs);
        model.addAttribute("rule", selected);
        model.addAttribute("tab", tabs.stream().filter(t -> t.ruleId().equals(selected)).findFirst().orElse(null));
        model.addAttribute("all", all);
        model.addAttribute("items", selected == null ? List.of() : service.results(selected, all));
        model.addAttribute("run", service.latestRun().orElse(null));
        return "check/checks";
    }

    @PostMapping("/checks/run")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String run(@RequestParam(required = false) String rule, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("ran", service.run("MANUAL", null));
        } catch (CheckException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        if (rule != null && !rule.isBlank()) {
            ra.addAttribute("rule", rule);
        }
        return "redirect:/checks";
    }
}

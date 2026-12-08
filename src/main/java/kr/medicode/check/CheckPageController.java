package kr.medicode.check;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.medicode.common.Concurrency;

/**
 * 점검 결과 화면(SCR-07). 규칙 탭, 검토 대상 목록(CHK-004는 후속 코드와 근거, CHK-005는 같은 코드끼리 묶음).
 * 보기는 모든 역할, [다시 점검]은 담당자·관리자. 처리(조치 완료·정상 예외, 일괄)는 review 패키지(MDC-020)가 받는다.
 * 거르기: 처리 상태(미처리·조치 완료·정상 예외), 우선 검토만, 해소 포함.
 */
@Controller
public class CheckPageController {

    private static final Set<String> STATUSES = Set.of("OPEN", "DONE", "EXCEPT");

    private final CheckService service;

    public CheckPageController(CheckService service) {
        this.service = service;
    }

    @GetMapping("/checks")
    public String page(@RequestParam(required = false) String rule, @RequestParam(defaultValue = "false") boolean all,
                       @RequestParam(required = false) String status, @RequestParam(defaultValue = "false") boolean urgent,
                       @RequestParam(defaultValue = "false") boolean oldest, @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) String q, Authentication auth, Model model) {
        List<CheckViews.RuleTab> tabs = service.tabs();
        String selected = tabs.stream().map(CheckViews.RuleTab::ruleId).filter(id -> id.equals(rule)).findFirst()
                .orElse(tabs.isEmpty() ? null : tabs.get(0).ruleId());
        CheckViews.RuleTab tab = tabs.stream().filter(t -> t.ruleId().equals(selected)).findFirst().orElse(null);
        String st = STATUSES.contains(String.valueOf(status)) ? status : null;
        CheckViews.ResultPage result = selected == null ? new CheckViews.ResultPage(List.of(), 0, 1, CheckService.PAGE_SIZE)
                : service.resultPage(selected, all, st, urgent,
                        // 그룹으로 묶는 규칙(CHK-005)은 같은 그룹이 붙어 있어야 해서 정렬을 바꾸지 않는다
                        oldest && (tab == null || !tab.countByGroup()), q, page);
        List<CheckViews.ResultItem> items = result.items();
        // 그룹으로 처리하는 규칙(CHK-005)은 그룹 머리에 고르기 칸 하나. 그룹 안 미처리 대상 하나를 보내면 서버가 그룹 전체를 처리한다
        Map<String, Long> groupPick = new HashMap<>();
        if (tab != null && tab.countByGroup()) {
            items.stream().map(CheckViews.ResultItem::row).filter(CheckViews.ResultRow::handleable)
                    .forEach(r -> groupPick.putIfAbsent(r.groupKey(), r.resultId()));
        }
        model.addAttribute("tabs", tabs);
        model.addAttribute("rule", selected);
        model.addAttribute("tab", tab);
        model.addAttribute("all", all);
        model.addAttribute("status", st);
        model.addAttribute("urgent", urgent);
        model.addAttribute("oldest", oldest);
        // 화면(입력칸·쪽 링크·처리 폼·CSV 링크)에는 원래 검색어를 둔다. LIKE 이스케이프는 SQL에 넘길 때 한 번만 한다
        model.addAttribute("q", q == null || q.isBlank() ? null : q.strip());
        model.addAttribute("items", items);
        model.addAttribute("result", result);
        model.addAttribute("groupPick", groupPick);
        model.addAttribute("canHandle", auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_STAFF".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority())));
        model.addAttribute("handleableCount", items.stream().filter(x -> x.row().handleable()).count());
        model.addAttribute("run", service.latestRun().orElse(null));
        model.addAttribute("pending", service.pendingProposals());
        return "check/checks";
    }

    @PostMapping("/checks/run")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String run(@RequestParam(required = false) String rule, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("ran", Concurrency.retry(() -> service.run("MANUAL", null)));
        } catch (CheckException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        if (rule != null && !rule.isBlank()) {
            ra.addAttribute("rule", rule);
        }
        return "redirect:/checks";
    }
}

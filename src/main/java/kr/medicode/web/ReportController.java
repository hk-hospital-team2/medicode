package kr.medicode.web;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 부서장·약사위원회 보고용 1쪽 요약(인쇄용). 대시보드 숫자를 그대로 다시 쓰고, 이번 주 처리·승인 건수와
 * 오래 걸린 우선 검토를 더한다. 인쇄하면 공통 틀의 결재란 머리(layout print-head)가 붙는다. 로그인한 사람 모두 본다.
 */
@Controller
public class ReportController {

    /** 오래 걸린 우선 검토 줄 수(1쪽에 들어가게) */
    static final int AGING = 10;

    private final DashboardService service;

    public ReportController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/reports/summary")
    public String summary(Model model) {
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        model.addAttribute("d", service.summary());
        model.addAttribute("weekFrom", monday);
        model.addAttribute("week", service.weekCounts(monday.atStartOfDay()));
        model.addAttribute("aging", service.oldestUrgent(AGING));
        return "reports/summary";
    }
}

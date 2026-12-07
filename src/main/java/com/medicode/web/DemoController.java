package com.medicode.web;

import com.medicode.auth.CurrentUser;
import com.medicode.demo.AccuracyService;
import com.medicode.demo.DemoService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 점검 정확도(MDC-025)와 시연용 가상 품목(CHK-002·CHK-010) 화면. */
@Controller
public class DemoController {

    private final AccuracyService accuracy;
    private final DemoService demo;
    private final CurrentUser currentUser;

    public DemoController(AccuracyService accuracy, DemoService demo, CurrentUser currentUser) {
        this.accuracy = accuracy;
        this.demo = demo;
        this.currentUser = currentUser;
    }

    /** 열 때마다 가상 품목을 현재 심평원 판으로 다시 만들어 측정한다 (DB는 바꾸지 않음). */
    @GetMapping("/accuracy")
    public String accuracy(Model model) {
        model.addAttribute("page", "accuracy");
        model.addAttribute("demoCount", demo.count());
        try {
            model.addAttribute("report", accuracy.measure());
        } catch (com.medicode.common.BusinessException e) {
            model.addAttribute("measureError", e.getMessage());
        }
        return "accuracy";
    }

    @PostMapping("/admin/demo-insert")
    public String insert(RedirectAttributes ra) {
        return ViewSupport.run(ra, "/accuracy", () -> demo.insert(currentUser.requireAdmin()));
    }

    @PostMapping("/admin/demo-remove")
    public String remove(RedirectAttributes ra) {
        return ViewSupport.run(ra, "/accuracy", () -> demo.remove(currentUser.requireAdmin()));
    }
}

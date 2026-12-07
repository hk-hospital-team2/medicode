package com.medicode.web;

import com.medicode.auth.CurrentUser;
import com.medicode.pay.PayService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 급여 여부 조회 (MDC-026): 품목 상세의 [급여 여부 조회] 버튼. 품목 하나만 조회하고 결과를 그 화면에 보여 준다. */
@Controller
public class PayController {

    private final PayService pay;
    private final CurrentUser currentUser;

    public PayController(PayService pay, CurrentUser currentUser) {
        this.pay = pay;
        this.currentUser = currentUser;
    }

    @PostMapping("/pay/check")
    public String check(@RequestParam String code, @RequestParam String back, RedirectAttributes ra) {
        currentUser.require();
        ra.addFlashAttribute("pay", pay.lookup(code));
        return "redirect:" + (back.startsWith("/") && !back.startsWith("//") ? back : "/work");
    }
}

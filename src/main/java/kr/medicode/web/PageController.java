package kr.medicode.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 로그인 화면. 첫 화면(대시보드)은 DashboardController. */
@Controller
public class PageController {

    @GetMapping("/login")
    public String login() {
        return "login";
    }
}

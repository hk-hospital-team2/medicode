package kr.medicode.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 로그인 화면. 첫 화면(대시보드)은 DashboardController. */
@Controller
public class PageController {

    /** min: 잠금이 풀리기까지 남은 분(SecurityConfig 실패 처리가 붙여 준다). 숫자가 아니거나 범위 밖이면 무시한다 */
    @GetMapping("/login")
    public String login(@RequestParam(required = false) String min, Model model) {
        if (min != null && min.matches("\\d{1,4}")) {
            model.addAttribute("lockMinutes", Integer.parseInt(min));
        }
        return "login";
    }
}

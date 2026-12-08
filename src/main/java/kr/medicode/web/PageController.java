package kr.medicode.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import kr.medicode.user.SettingService;

/** 로그인 화면. 첫 화면(대시보드)은 DashboardController. */
@Controller
public class PageController {

    private final SettingService settings;

    public PageController(SettingService settings) {
        this.settings = settings;
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("lockMinutes", settings.lockMinutes());   // 설정 화면에서 바꾼 잠금 시간
        return "login";
    }
}

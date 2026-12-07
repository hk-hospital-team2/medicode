package com.medicode.web;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginController {

    @GetMapping("/login")
    public String login(HttpSession session, Model model) {
        Object err = session.getAttribute("loginError");
        if (err != null) {
            model.addAttribute("loginError", err);
            session.removeAttribute("loginError");
        }
        return "login";
    }
}

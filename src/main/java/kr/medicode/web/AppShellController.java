package kr.medicode.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import kr.medicode.common.MedicodeProperties;

/**
 * 시안(ImJongSeo/ui)을 그대로 쓴 화면(/app)의 진입점. 화면 파일은 static/app 에 있고,
 * 로그인한 사람·역할과 로그아웃에 쓸 CSRF 토큰만 여기서 알려 준다. 권한 검사는 기존 API 가 그대로 한다.
 */
@Controller
public class AppShellController {

    private final MedicodeProperties properties;

    public AppShellController(MedicodeProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/app")
    public String app() {
        return "redirect:/app/index.html";
    }

    @GetMapping("/app/me")
    @ResponseBody
    public Map<String, Object> me(Authentication auth, CsrfToken csrf) {
        List<String> roles = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .map(a -> a.replaceFirst("^ROLE_", "")).toList();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", auth.getName());
        m.put("roles", roles);
        m.put("hospital", properties.hospitalLabel());   // 가상 병원 표기(MDC-028)
        m.put("csrfParam", csrf.getParameterName());
        m.put("csrfHeader", csrf.getHeaderName());
        m.put("csrfToken", csrf.getToken());
        return m;
    }
}

package kr.medicode.user;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.medicode.audit.AuditService;
import kr.medicode.external.MfdsService;

/** 설정·계정 화면(SCR-11, SET-001, 관리자). 운영 규칙 안내, 로그인 잠금 값 바꾸기, 계정 잠금 풀기 */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class SettingPageController {

    private final SettingService settings;
    private final SettingMapper mapper;
    private final UserMapper users;
    private final MfdsService mfds;
    private final AuditService audit;

    public SettingPageController(SettingService settings, SettingMapper mapper, UserMapper users, MfdsService mfds,
                                 AuditService audit) {
        this.settings = settings;
        this.mapper = mapper;
        this.users = users;
        this.mfds = mfds;
        this.audit = audit;
    }

    @GetMapping("/settings")
    public String view(Model model) {
        model.addAttribute("items", settings.items());
        model.addAttribute("accounts", mapper.accounts());
        model.addAttribute("mfds", mfds.status());
        model.addAttribute("rules", mapper.rules());
        return "user/settings";
    }

    @PostMapping("/settings")
    public String save(@RequestParam String key, @RequestParam String value, Authentication auth, RedirectAttributes ra) {
        try {
            SettingService.Item i = settings.update(key, value, auth.getName());
            ra.addFlashAttribute("saved", i.def().label() + "을(를) " + i.value() + i.def().unit() + "(으)로 바꿨습니다.");
        } catch (ResponseStatusException e) {
            ra.addFlashAttribute("error", e.getReason());
        }
        return "redirect:/settings";
    }

    @PostMapping("/settings/accounts/{loginId}/unlock")
    public String unlock(@PathVariable String loginId, RedirectAttributes ra) {
        if (users.findByLoginId(loginId).isEmpty()) {
            ra.addFlashAttribute("error", "없는 계정입니다.");
            return "redirect:/settings";
        }
        users.resetFailures(loginId);
        audit.record("ACCOUNT_UNLOCK", "USER", loginId, "실패 횟수·잠금 풀기");
        ra.addFlashAttribute("saved", loginId + " 계정의 잠금을 풀었습니다.");
        return "redirect:/settings";
    }
}

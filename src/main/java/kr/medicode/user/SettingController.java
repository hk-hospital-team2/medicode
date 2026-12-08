package kr.medicode.user;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 설정 API(SET-002, 관리자). 값이 범위를 벗어나면 400 */
@RestController
@PreAuthorize("hasRole('ADMIN')")
public class SettingController {

    public record Change(String key, String value) {
    }

    private final SettingService settings;

    public SettingController(SettingService settings) {
        this.settings = settings;
    }

    @GetMapping("/api/settings")
    public List<SettingService.Item> list() {
        return settings.items();
    }

    @PutMapping("/api/settings")
    public SettingService.Item update(@RequestBody Change change, Authentication auth) {
        return settings.update(change.key(), change.value(), auth.getName());
    }
}

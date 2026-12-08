package kr.medicode.user;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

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
    public ResponseEntity<Object> update(@RequestBody Change change, Authentication auth) {
        try {
            return ResponseEntity.ok(settings.update(change.key(), change.value(), auth.getName()));
        } catch (ResponseStatusException e) {
            // 기본 오류 응답에는 사유가 빠져 화면(/app)에 "요청에 실패했습니다(400)"만 보였다. 사유를 그대로 돌려준다
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason() == null ? "저장하지 못했습니다." : e.getReason()));
        }
    }
}

package kr.medicode.external;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import kr.medicode.external.MfdsRecords.Status;

/** 식약처 수집 API(EXT-004 지금 수집, EXT-005 상태). 수집은 관리자, 상태 보기는 모두. */
@RestController
public class MfdsController {

    private final MfdsService service;
    private final MfdsHttpSource source;

    public MfdsController(MfdsService service, MfdsHttpSource source) {
        this.service = service;
        this.source = source;
    }

    /** EXT-004: 202 수집 결과 / 502 식약처 오류(마지막 성공 시각 포함) / 503 인증키 없음 */
    @PostMapping("/api/mfds/collect")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> collect() {
        try {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.collect());
        } catch (MfdsException e) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("message", e.getMessage());
            body.put("lastSuccessAt", service.status(source.keyConfigured()).lastSuccessAt());
            return ResponseEntity.status(e.status()).body(body);
        }
    }

    /** EXT-005 */
    @GetMapping("/api/mfds/status")
    public Status status() {
        return service.status(source.keyConfigured());
    }
}

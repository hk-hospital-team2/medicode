package kr.medicode.external;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 식약처 수집 API(EXT-004 지금 수집, EXT-005 상태). 수집은 관리자, 상태 보기는 모두. */
@RestController
public class MfdsController {

    private final MfdsService service;

    public MfdsController(MfdsService service) {
        this.service = service;
    }

    /**
     * EXT-004: 두 API를 끝까지 받아 저장·대조한다(끝날 때까지 기다림). 200 {fetchId, supplyTotal, recallTotal, inserted,
     * matchedItems, runId, newCnt, keepCnt, reopenCnt, resolvedCnt} / 503 인증 키 없음 / 502 {message, lastSuccessAt}
     */
    @PostMapping("/api/mfds/collect")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> collect(Authentication auth) {
        if (!service.enabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error("공공데이터포털 인증 키가 없어 식약처 수집이 꺼져 있습니다."));
        }
        try {
            return ResponseEntity.ok(service.collect("MANUAL", auth == null ? null : auth.getName()));
        } catch (MfdsException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(error(e.getMessage()));
        }
    }

    /** EXT-005: 켜짐 여부, 수집 시각, 마지막 성공·마지막 시도, 저장된 공지 수, 걸린 원내 품목 수 */
    @GetMapping("/api/mfds/status")
    public MfdsViews.Status status() {
        return service.status();
    }

    private Map<String, Object> error(String message) {
        MfdsViews.Fetch last = service.status().lastSuccess();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", message);
        body.put("lastSuccessAt", last == null ? null : last.finishedAt());
        return body;
    }
}

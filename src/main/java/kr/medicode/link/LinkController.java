package kr.medicode.link;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 자동 연결 API(LINK-001, LINK-003). */
@RestController
public class LinkController {

    private final LinkAutoService service;

    public LinkController(LinkAutoService service) {
        this.service = service;
    }

    /** LINK-001 자동 연결 실행(현재 판): 200 결과 / 409 현재 판 없음. 담당자·관리자 */
    @PostMapping("/api/link/auto")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public ResponseEntity<Object> run() {
        try {
            return ResponseEntity.ok(service.run(null));
        } catch (LinkException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    /** LINK-003 연결 현황(방식별 품목 수) */
    @GetMapping("/api/links")
    public LinkViews.Summary summary() {
        return service.summary();
    }
}

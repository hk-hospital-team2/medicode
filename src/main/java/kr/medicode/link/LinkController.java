package kr.medicode.link;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 자동 연결 API(LINK-001, LINK-003)와 미연결 품목 후보(LINK-002, MDC-011). */
@RestController
public class LinkController {

    private final LinkAutoService service;
    private final CandidateService candidates;

    public LinkController(LinkAutoService service, CandidateService candidates) {
        this.service = service;
        this.candidates = candidates;
    }

    /** LINK-002 후보: 지금 연결이 '연결 없음'인 품목의 후보 점수 상위 5개. 연결 없음이 아니거나 없는 품목이면 404 */
    @GetMapping("/api/items/{id}/candidates")
    public ResponseEntity<CandidateService.Unlinked> candidates(@PathVariable long id) {
        return ResponseEntity.of(candidates.of(id));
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

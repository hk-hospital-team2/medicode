package kr.medicode.review;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import kr.medicode.common.Concurrency;
import kr.medicode.review.HandleViews.BulkRequest;
import kr.medicode.review.HandleViews.HandleRequest;

/** 점검 결과 처리 API(CHECK-005 처리, CHECK-006 일괄 처리). 담당자·관리자만. */
@RestController
@PreAuthorize("hasAnyRole('STAFF','ADMIN')")
public class ReviewController {

    private final HandleService service;

    public ReviewController(HandleService service) {
        this.service = service;
    }

    /** CHECK-005 {status: DONE|EXCEPT, note}: 200 / 400 근거 없음 / 404 없음 / 409 이미 처리·해소 */
    @PutMapping("/api/checks/{id}")
    public ResponseEntity<Object> handle(@PathVariable long id, @RequestBody HandleRequest body) {
        try {
            return ResponseEntity.ok(Concurrency.retry(() -> service.handle(id, body.status(), body.note())));
        } catch (HandleException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    /** CHECK-006 {ids, status, note}: 200 처리·건너뜀 건수 / 400 */
    @PutMapping("/api/checks/bulk")
    public ResponseEntity<Object> handleBulk(@RequestBody BulkRequest body) {
        try {
            return ResponseEntity.ok(Concurrency.retry(() -> service.handleBulk(body.ids(), body.status(), body.note())));
        } catch (HandleException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }
}

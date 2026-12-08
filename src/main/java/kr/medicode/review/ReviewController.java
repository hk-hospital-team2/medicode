package kr.medicode.review;


import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import kr.medicode.common.Concurrency;
import kr.medicode.review.HandleViews.BulkRequest;
import kr.medicode.review.HandleViews.HandleRequest;
import kr.medicode.review.HandleViews.ReopenRequest;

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
        return ResponseEntity.ok(Concurrency.retry(() -> service.handle(id, body.status(), body.note())));
    }

    /** 잘못 처리한 것을 미처리로 되돌리기 {reason}: 관리자만. 200 / 400 사유 없음 / 404 / 409 미처리·해소 */
    @PutMapping("/api/checks/{id}/reopen")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> reopen(@PathVariable long id, @RequestBody(required = false) ReopenRequest body) {
        return ResponseEntity.ok(Concurrency.retry(() -> service.reopen(id, body == null ? null : body.reason())));
    }

    /** CHECK-006 {ids, status, note}: 200 처리·건너뜀 건수 / 400 */
    @PutMapping("/api/checks/bulk")
    public ResponseEntity<Object> handleBulk(@RequestBody BulkRequest body) {
        return ResponseEntity.ok(Concurrency.retry(() -> service.handleBulk(body.ids(), body.status(), body.note())));
    }
}

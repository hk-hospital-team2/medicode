package kr.medicode.review;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import kr.medicode.common.Concurrency;
import kr.medicode.review.ProposalViews.CreateRequest;
import kr.medicode.review.ProposalViews.ProposalRow;
import kr.medicode.review.ProposalViews.RejectRequest;

/** 연결 변경 제안·승인 API(REVIEW-001, 003~006). 제안은 담당자·관리자, 결재는 승인자·관리자(본인 제안 제외). */
@RestController
public class ProposalController {

    private final ProposalService service;

    public ProposalController(ProposalService service) {
        this.service = service;
    }

    /** REVIEW-001 {itemId, newInsCode, reason, sourceResultId?}: 201 {id, status} / 400 / 404 / 409 대기 제안 있음 */
    @PostMapping("/api/proposals")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public ResponseEntity<Object> create(@RequestBody CreateRequest body) {
        try {
            long id = service.create(body.itemId(), body.newInsCode(), body.reason(), body.sourceResultId());
            return ResponseEntity.created(URI.create("/api/proposals/" + id)).body(Map.of("id", id, "status", "PENDING"));
        } catch (ProposalException e) {
            return error(e);
        }
    }

    /** REVIEW-003 제안 목록(status 없으면 모두) */
    @GetMapping("/api/proposals")
    @PreAuthorize("hasAnyRole('APPROVER','ADMIN')")
    public List<ProposalRow> list(@RequestParam(required = false) String status) {
        return service.list(status);
    }

    /** REVIEW-004 상세 + 승인 전 확인 3가지: 승인자·관리자 또는 제안자 */
    @GetMapping("/api/proposals/{id}")
    public ResponseEntity<Object> detail(@PathVariable long id, Authentication auth) {
        try {
            return ResponseEntity.ok(service.detail(id, ReviewPageController.decider(auth)));
        } catch (ProposalException e) {
            return error(e);
        }
    }

    /** REVIEW-005 승인: 200 {재점검 결과} / 403 본인 제안 / 409 이미 결재 / 422 확인 실패(precheck 포함) */
    @PostMapping("/api/proposals/{id}/approve")
    @PreAuthorize("hasAnyRole('APPROVER','ADMIN')")
    public ResponseEntity<Object> approve(@PathVariable long id) {
        try {
            return ResponseEntity.ok(Concurrency.retry(() -> service.approve(id)));
        } catch (ProposalException e) {
            return error(e);
        }
    }

    /** REVIEW-006 반려 {reason}: 200 / 400 사유 없음 / 403 본인 제안 / 409 이미 결재 */
    @PostMapping("/api/proposals/{id}/reject")
    @PreAuthorize("hasAnyRole('APPROVER','ADMIN')")
    public ResponseEntity<Object> reject(@PathVariable long id, @RequestBody(required = false) RejectRequest body) {
        try {
            service.reject(id, body == null ? null : body.reason());
            return ResponseEntity.ok(Map.of("id", id, "status", "REJECTED"));
        } catch (ProposalException e) {
            return error(e);
        }
    }

    private static ResponseEntity<Object> error(ProposalException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", e.getMessage());
        if (e.precheck() != null) {
            body.put("precheck", e.precheck());
        }
        return ResponseEntity.status(e.status()).body(body);
    }
}

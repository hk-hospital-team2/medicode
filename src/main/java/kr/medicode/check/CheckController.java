package kr.medicode.check;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import kr.medicode.common.Concurrency;

/** 점검 API(CHECK-002 규칙별 요약, CHECK-003 검토 대상 목록, CHECK-007 재점검, CHECK-008 최근 재점검). */
@RestController
public class CheckController {

    private final CheckService service;

    public CheckController(CheckService service) {
        this.service = service;
    }

    /** CHECK-002 규칙별 검토 대상·미처리·우선 검토 수(해소 제외, CHK-005는 그룹 수) */
    @GetMapping("/api/checks/summary")
    public List<CheckViews.RuleTab> summary() {
        return service.tabs();
    }

    /** CHECK-003 한 규칙의 검토 대상(all=true 면 해소 포함, status·urgent 로 거름). 상세 값(후속 코드 근거 등)을 함께 준다 */
    @GetMapping("/api/checks")
    public List<CheckViews.ResultItem> list(@RequestParam String rule, @RequestParam(defaultValue = "false") boolean all,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(defaultValue = "false") boolean urgent) {
        return service.results(rule, all, status, urgent);
    }

    /** CHECK-007 재점검(현재 판, MANUAL): 200 결과 / 409 현재 판 없음. 담당자·관리자 */
    @PostMapping("/api/checks/run")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public ResponseEntity<Object> run() {
        try {
            return ResponseEntity.ok(Concurrency.retry(() -> service.run("MANUAL", null)));
        } catch (CheckException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    /** CHECK-008 최근 재점검: 200 / 204 아직 없음 */
    @GetMapping("/api/checks/runs/latest")
    public ResponseEntity<CheckViews.RunView> latestRun() {
        return service.latestRun().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }
}

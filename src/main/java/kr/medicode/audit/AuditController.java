package kr.medicode.audit;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 감사 이력(HIST-002)·작업 기록(HIST-003) API. 조회만 있고 수정·삭제 API는 없다. */
@RestController
public class AuditController {

    private final AuditQueryService service;

    public AuditController(AuditQueryService service) {
        this.service = service;
    }

    @GetMapping("/api/audit")
    public AuditViews.LogPage list(@RequestParam(required = false) String user,
                                   @RequestParam(required = false) String action,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(required = false) String target,
                                   @RequestParam(defaultValue = "1") int page, Authentication auth) {
        AuditViews.LogPage result = service.logs(AuditQueryService.filter(user, action, from, to, target), page);
        return AuditPageController.hasRole(auth, "ROLE_ADMIN") ? result : result.withoutIp();
    }

    /** 이력에 실제로 남은 작업 종류와 화면 이름(/app 처리이력의 작업 고르기) */
    @GetMapping("/api/audit/actions")
    public List<Map<String, String>> actions() {
        return service.actions().stream().map(a -> Map.of("code", a, "label", AuditViews.actionLabel(a))).toList();
    }

    @GetMapping("/api/jobs")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditViews.JobRow> jobs() {
        return service.jobs();
    }
}

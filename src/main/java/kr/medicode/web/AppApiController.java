package kr.medicode.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import kr.medicode.audit.AuditService;
import kr.medicode.external.MakerChangeService;
import kr.medicode.external.MfdsException;
import kr.medicode.external.MfdsService;
import kr.medicode.external.MfdsViews.FetchStep;
import kr.medicode.external.MfdsViews.NewNotice;
import kr.medicode.link.LinkAutoService;
import kr.medicode.link.LinkViews;
import kr.medicode.stdcode.StdCompareService;
import kr.medicode.stdcode.StdLoadService;
import kr.medicode.stdcode.StdYearStep;
import kr.medicode.user.SettingMapper;
import kr.medicode.user.UserMapper;

/**
 * 시안 화면(/app)이 쓰는 조회 API. 팀 화면이 이미 보여 주는 값(해마다 바뀐 양, 병원 영향 품목, 식약처 수집별 비교)을
 * 서비스에서 그대로 꺼내 JSON 으로만 내보낸다. 권한은 팀 화면과 같다.
 */
@RestController
public class AppApiController {

    private static final int NEW_NOTICE_MAX = 200;

    private final StdCompareService compares;
    private final StdLoadService versions;
    private final MfdsService mfds;
    private final LinkAutoService links;
    private final MakerChangeService makers;
    private final SettingMapper settings;
    private final UserMapper users;
    private final AuditService audit;

    public AppApiController(StdCompareService compares, StdLoadService versions, MfdsService mfds,
                            LinkAutoService links, MakerChangeService makers, SettingMapper settings,
                            UserMapper users, AuditService audit) {
        this.compares = compares;
        this.versions = versions;
        this.mfds = mfds;
        this.links = links;
        this.makers = makers;
        this.settings = settings;
        this.users = users;
        this.audit = audit;
    }

    /** MDC-003 ⑤ 해마다 바뀐 양: 적재가 끝난 이웃한 두 판마다 행 수 증감과 비교 결과(아직 비교 전이면 compare 가 null) */
    @GetMapping("/api/std/year-steps")
    @PreAuthorize("hasRole('ADMIN')")
    public List<StdYearStep> yearSteps() {
        return compares.yearSteps(versions.versions());
    }

    /** MDC-004 비교 한 건의 병원 영향 품목(지금 연결 기준). 없는 비교면 404 */
    @GetMapping("/api/std/compare/{id}/affected")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<StdCompareService.Affected> affected(@PathVariable long id) {
        return compares.affected(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** MDC-027 ① 최근 수집마다 바로 앞 성공 수집과 비교(공지 증감, 새로 걸린·해소된 품목) */
    @GetMapping("/api/mfds/steps")
    public List<FetchStep> mfdsSteps() {
        return mfds.recentSteps();
    }

    /** 한 수집에서 처음 저장한 공지(원내 품목에 걸린 것 먼저) */
    @GetMapping("/api/mfds/fetches/{id}/new-notices")
    public List<NewNotice> newNotices(@PathVariable long id, @RequestParam(defaultValue = "50") int limit) {
        return mfds.newNotices(id, Math.max(1, Math.min(limit, NEW_NOTICE_MAX)));
    }

    /** 자동 연결 화면의 '확인 필요'(업체명 다름·비교 불가)와 '연결 없음' 목록(모든 역할) */
    @GetMapping("/api/links/details")
    public Map<String, Object> linkDetails() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("packChecks", links.packChecks().stream().map(AppApiController::packCheck).toList());
        body.put("nones", links.noneItems());
        return body;
    }

    private static Map<String, Object> packCheck(LinkViews.PackCheckRow r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("itemId", r.itemId());
        m.put("hospCode", r.hospCode());
        m.put("ingredient", r.ingredient());
        m.put("spec", r.spec());
        m.put("insCode", r.insCode());
        m.put("hospCompany", r.hospCompany());
        m.put("stdCompanies", r.stdCompanies());
        m.put("reason", r.reason());
        m.put("uncomparable", r.uncomparable());
        return m;
    }

    /** 계정 목록(잠금 여부 포함). 관리자 */
    @GetMapping("/api/accounts")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> accounts() {
        return settings.accounts().stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("loginId", a.loginId());
            m.put("displayName", a.displayName());
            m.put("role", a.role());
            m.put("enabled", a.enabled());
            m.put("failedCount", a.failedCount());
            m.put("lockedUntil", a.lockedUntil());
            m.put("locked", a.locked());
            return m;
        }).toList();
    }

    /** 계정 잠금 풀기(팀 화면과 같은 처리·감사 기록). 관리자 */
    @PostMapping("/api/accounts/{loginId}/unlock")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> unlock(@PathVariable String loginId) {
        if (users.findByLoginId(loginId).isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("message", "없는 계정입니다."));
        }
        users.resetFailures(loginId);
        audit.record("ACCOUNT_UNLOCK", "USER", loginId, "실패 횟수·잠금 풀기");
        return ResponseEntity.ok(Map.of("loginId", loginId));
    }

    /** 제조사 변경 안내를 지금 병원 목록·입찰 후보와 다시 맞춰 보기. 담당자·관리자 */
    @PostMapping("/api/maker-changes/judge")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Map<String, Object> rejudge() {
        return Map.of("judged", makers.rejudge());
    }

    /** 저장된 식약처 공지로만 원내 품목과 다시 대조. 담당자·관리자 */
    @PostMapping("/api/mfds/match")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public ResponseEntity<Object> rematch() {
        try {
            return ResponseEntity.ok(mfds.rematch());
        } catch (MfdsException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}

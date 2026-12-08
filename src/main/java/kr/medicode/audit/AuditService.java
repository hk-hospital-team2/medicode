package kr.medicode.audit;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 감사 이력 쓰기 공통 부품(MDC-022). 모든 기능이 이 서비스 하나로 기록한다.
 * 추가만 한다. 수정·삭제 메서드를 두지 않는다.
 */
@Service
public class AuditService {

    private final AuditMapper mapper;

    public AuditService(AuditMapper mapper) {
        this.mapper = mapper;
    }

    /** 현재 로그인한 사람 이름과 요청 IP로 기록한다(요청 밖에서 부르면 IP는 비운다). */
    public void record(String action, String targetType, String targetId, String detail) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        String actor = a == null ? null : a.getName();
        String role = a == null ? null : a.getAuthorities().stream().findFirst()
                .map(g -> g.getAuthority().replace("ROLE_", "")).orElse(null);
        insert(actor, role, action, targetType, targetId, detail, clientIp());
    }

    /** 배경 작업(적재 등)처럼 로그인 정보가 없는 스레드에서, 작업을 시작한 사람 이름으로 기록한다. */
    public void recordFor(String actor, String action, String targetType, String targetId, String detail) {
        insert(actor, null, action, targetType, targetId, detail, null);
    }

    /** 로그인 전처럼 인증 정보가 없을 때 주체와 IP를 직접 넘겨 기록한다. */
    public void recordAs(String actor, String action, String detail, String ip) {
        insert(actor, null, action, "USER", actor, detail, ip);
    }

    /**
     * 열 길이에 맞춰 잘라 넣는다(12-08 보안 입력 QA: 로그인 화면에 아주 긴 아이디를 넣으면 actor_login(50자)이 넘쳐
     * 기록이 실패하고 500 이 났다. 그 실패 기록이야말로 남아야 하는 것이다).
     */
    private void insert(String actor, String role, String action, String targetType, String targetId, String detail, String ip) {
        mapper.insert(clip(actor, 50), role, action, targetType, clip(targetId, 100), clip(detail, DETAIL_MAX), clip(ip, 45));
    }

    /** detail 은 TEXT(65,535바이트). 한글 3바이트로 쳐도 넘지 않게 */
    static final int DETAIL_MAX = 20_000;

    /** 글자(코드 포인트) 단위로 잘라 뒤에 … 를 붙인다 */
    static String clip(String s, int max) {
        if (s == null || s.codePointCount(0, s.length()) <= max) {
            return s;
        }
        return s.substring(0, s.offsetByCodePoints(0, max - 1)) + "…";
    }

    /** 지금 처리 중인 화면 요청의 IP. 자동 작업처럼 요청이 없으면 null */
    static String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) {
            HttpServletRequest r = a.getRequest();
            return r.getRemoteAddr();
        }
        return null;
    }
}

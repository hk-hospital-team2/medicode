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
        mapper.insert(actor, role, action, targetType, targetId, detail, clientIp());
    }

    /** 배경 작업(적재 등)처럼 로그인 정보가 없는 스레드에서, 작업을 시작한 사람 이름으로 기록한다. */
    public void recordFor(String actor, String action, String targetType, String targetId, String detail) {
        mapper.insert(actor, null, action, targetType, targetId, detail, null);
    }

    /** 로그인 전처럼 인증 정보가 없을 때 주체와 IP를 직접 넘겨 기록한다. */
    public void recordAs(String actor, String action, String detail, String ip) {
        mapper.insert(actor, null, action, "USER", actor, detail, ip);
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

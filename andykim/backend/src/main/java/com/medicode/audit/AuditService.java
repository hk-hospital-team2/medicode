package com.medicode.audit;

import com.medicode.auth.AppUser;
import com.medicode.common.Texts;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 감사 이력: 데이터를 바꾸는 작업, 로그인·로그아웃, 권한 없는 요청을 처리자·시각·IP·근거와 함께 남긴다.
 * 수정·삭제 기능은 두지 않고, 앱 DB 계정도 SELECT·INSERT만 가진다 (MDC-022).
 */
@Service
public class AuditService {

    private final AuditMapper mapper;

    public AuditService(AuditMapper mapper) {
        this.mapper = mapper;
    }

    public void log(AppUser user, String action, String target, String detail) {
        logAs(user == null ? "시스템" : user.name, user == null ? "자동 작업" : user.roleLabel, action, target, detail);
    }

    /** 로그인 실패처럼 사용자 정보가 없을 때 이름을 직접 적는다. */
    public void logAs(String userName, String roleLabel, String action, String target, String detail) {
        AuditLog l = new AuditLog();
        l.userName = Texts.cut(userName, 30);
        l.roleLabel = Texts.cut(roleLabel, 40);
        l.ip = clientIp();
        l.action = Texts.cut(action, 60);
        l.target = Texts.cut(target, 200);
        l.detail = Texts.cut(detail, 2000);
        mapper.insert(l);
    }

    /** 요청 처리 중이면 접속 IP (프록시 뒤라면 X-Forwarded-For의 첫 값), 자동 작업이면 null. */
    private static String clientIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a)) {
            return null;
        }
        HttpServletRequest req = a.getRequest();
        String fwd = req.getHeader("X-Forwarded-For");
        String ip = fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : req.getRemoteAddr();
        return Texts.cut(ip, 45);
    }

    public List<AuditLog> recent(int limit) {
        return mapper.recent(limit);
    }

    public List<AuditLog> forTarget(String code, int limit) {
        return mapper.forTarget(code, limit);
    }

    public int count() {
        return mapper.count();
    }

    public static class AuditLog {
        public Long logId;
        public java.time.LocalDateTime loggedAt;
        public String userName;
        public String roleLabel;
        public String ip;
        public String action;
        public String target;
        public String detail;
    }

    @Mapper
    public interface AuditMapper {
        @Insert("INSERT INTO audit_log (user_name, role_label, ip, action, target, detail) VALUES (#{userName}, #{roleLabel}, #{ip}, #{action}, #{target}, #{detail})")
        void insert(AuditLog log);

        @Select("SELECT * FROM audit_log ORDER BY log_id DESC LIMIT #{limit}")
        List<AuditLog> recent(@Param("limit") int limit);

        @Select("SELECT * FROM audit_log WHERE target LIKE CONCAT('%', #{code}, '%') ORDER BY log_id DESC LIMIT #{limit}")
        List<AuditLog> forTarget(@Param("code") String code, @Param("limit") int limit);

        @Select("SELECT COUNT(*) FROM audit_log")
        int count();
    }
}

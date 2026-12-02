package kr.medicode.audit;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** audit_log 쓰기. 추가(INSERT)만 있다. */
@Mapper
public interface AuditMapper {
    @Insert("""
            INSERT INTO audit_log (actor_login, actor_role, action, target_type, target_id, detail, client_ip)
            VALUES (#{actor}, #{role}, #{action}, #{targetType}, #{targetId}, #{detail}, #{ip})
            """)
    int insert(@Param("actor") String actor, @Param("role") String role, @Param("action") String action,
               @Param("targetType") String targetType, @Param("targetId") String targetId,
               @Param("detail") String detail, @Param("ip") String ip);
}

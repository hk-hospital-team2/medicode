package kr.medicode.audit;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * audit_log 쓰기. 추가(INSERT)만 있다.
 * 길이 자르기는 AuditService.clip 한곳에서 한다(뒤에 … 표시). 너무 긴 값(로그인 창의 긴 아이디, 긴 파일 이름, 주소 매개변수)이 오면 INSERT 가 'Data too long' 으로
 * 실패해 기록이 빠지고 화면이 500 이 되던 것을 막는다(로그인 실패 기록 누락 = 감사 우회).
 */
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

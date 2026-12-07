package kr.medicode.user;

import java.time.LocalDateTime;
import java.util.Optional;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface UserMapper {

    @Select("""
            SELECT user_id, login_id, display_name, password_hash, role, enabled, failed_count, locked_until
              FROM app_user WHERE login_id = #{loginId}
            """)
    Optional<AppUser> findByLoginId(@Param("loginId") String loginId);

    @Insert("""
            INSERT INTO app_user (login_id, display_name, password_hash, role)
            VALUES (#{loginId}, #{displayName}, #{passwordHash}, #{role})
            """)
    int insert(@Param("loginId") String loginId, @Param("displayName") String displayName,
               @Param("passwordHash") String passwordHash, @Param("role") String role);

    /**
     * 실패 한 번을 더하고, 이번이 maxFailures 번째 이상이면 lockUntil 까지 잠근다. 판정을 SQL 한 문장에서 해서
     * 동시에 들어온 실패가 서로의 잠금을 NULL 로 덮어쓰지 못한다(이미 걸린 잠금은 그대로 둔다).
     * locked_until 을 failed_count 보다 먼저 적어 '바뀌기 전' 횟수로 판정한다.
     */
    @Update("""
            UPDATE app_user
               SET locked_until = CASE WHEN failed_count + 1 >= #{maxFailures} THEN #{lockUntil} ELSE locked_until END,
                   failed_count = failed_count + 1
             WHERE login_id = #{loginId}
            """)
    int recordFailure(@Param("loginId") String loginId, @Param("maxFailures") int maxFailures,
                      @Param("lockUntil") LocalDateTime lockUntil);

    @Update("UPDATE app_user SET failed_count = 0, locked_until = NULL WHERE login_id = #{loginId}")
    int resetFailures(@Param("loginId") String loginId);
}

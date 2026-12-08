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

    @Update("UPDATE app_user SET failed_count = failed_count + 1, locked_until = #{lockedUntil} WHERE login_id = #{loginId}")
    int recordFailure(@Param("loginId") String loginId, @Param("lockedUntil") LocalDateTime lockedUntil);

    @Update("UPDATE app_user SET failed_count = 0, locked_until = NULL WHERE login_id = #{loginId}")
    int resetFailures(@Param("loginId") String loginId);
}

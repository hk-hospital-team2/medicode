package kr.medicode.user;

import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 설정 값(app_setting). 행이 없으면 서비스가 기본값을 쓴다. */
@Mapper
public interface SettingMapper {

    record Row(String settingKey, String settingValue, String updatedBy, java.time.LocalDateTime updatedAt) {
    }

    @Select("""
            SELECT s.setting_key, s.setting_value, u.login_id AS updated_by, s.updated_at
              FROM app_setting s LEFT JOIN app_user u ON u.user_id = s.updated_by
            """)
    List<Row> all();

    /** 계정 목록(비밀번호 해시는 읽지 않는다) */
    record Account(String loginId, String displayName, String role, boolean enabled, int failedCount,
                   java.time.LocalDateTime lockedUntil) {

        public boolean locked() {
            return lockedUntil != null && lockedUntil.isAfter(java.time.LocalDateTime.now());
        }
    }

    @Select("""
            SELECT login_id, display_name, role, enabled, failed_count, locked_until
              FROM app_user ORDER BY FIELD(role, 'STAFF', 'APPROVER', 'ADMIN'), login_id
            """)
    List<Account> accounts();

    /** 점검 규칙 표(check_rule): 대시보드 문제 건수에 넣는지, 그룹으로 세는지 */
    record Rule(String ruleId, String name, String priority, boolean countsInDashboard, boolean countByGroup) {
    }

    @Select("SELECT rule_id, name, priority, counts_in_dashboard, count_by_group FROM check_rule ORDER BY rule_id")
    List<Rule> rules();

    @Select("SELECT setting_value FROM app_setting WHERE setting_key = #{key}")
    String value(@Param("key") String key);

    @Insert("""
            INSERT INTO app_setting (setting_key, setting_value, updated_by, updated_at)
            VALUES (#{key}, #{value}, (SELECT user_id FROM app_user WHERE login_id = #{login}), NOW())
            ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_by = VALUES(updated_by),
                                    updated_at = VALUES(updated_at)
            """)
    int upsert(@Param("key") String key, @Param("value") String value, @Param("login") String login);
}

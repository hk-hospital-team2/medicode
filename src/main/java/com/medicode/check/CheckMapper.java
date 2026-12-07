package com.medicode.check;

import com.medicode.check.CheckModels.CheckResult;
import com.medicode.check.CheckModels.CheckRun;
import com.medicode.check.CheckModels.ItemLink;
import com.medicode.check.CheckModels.MasterRow;
import com.medicode.check.CheckModels.Override;
import com.medicode.check.CheckModels.RuleStat;
import com.medicode.check.CheckModels.RunItem;
import com.medicode.check.CheckModels.WorkRow;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CheckMapper {

    /** 현재 연결 코드 = 승인된 연결이 있으면 그 코드, 없으면 공고 원본의 "표준코드" 열. */
    @Select("SELECT COALESCE(o.to_code, h.std_col) FROM hosp_item h LEFT JOIN link_override o ON o.hosp_code = h.hosp_code")
    List<String> currentCodes();

    @Select("SELECT * FROM link_override")
    List<Override> overrides();

    @Select("SELECT * FROM link_override WHERE hosp_code = #{code}")
    Override override(@Param("code") String code);

    @Insert("REPLACE INTO link_override (hosp_code, from_code, to_code, proposal_id, approved_by) VALUES (#{hospCode}, #{fromCode}, #{toCode}, #{proposalId}, #{approvedBy})")
    void saveOverride(Override o);

    @Delete("DELETE FROM item_link")
    void clearLinks();

    void insertLinks(@Param("list") List<ItemLink> links);

    @Select("SELECT * FROM item_link WHERE hosp_code = #{code}")
    ItemLink link(@Param("code") String code);

    @Select("SELECT * FROM check_result")
    List<CheckResult> allResults();

    @Select("SELECT * FROM check_result WHERE hosp_code = #{code} AND active = 1 ORDER BY rule_id")
    List<CheckResult> resultsOf(@Param("code") String code);

    @Select("SELECT * FROM check_result WHERE rule_id = #{rule} AND hosp_code = #{code}")
    CheckResult result(@Param("rule") String rule, @Param("code") String code);

    @Select("SELECT hosp_code FROM check_result WHERE rule_id = #{rule} AND group_key = #{groupKey} AND active = 1 ORDER BY hosp_code")
    List<String> groupMembers(@Param("rule") String rule, @Param("groupKey") String groupKey);

    @Insert("INSERT INTO check_result (rule_id, hosp_code, group_key, cause, priority, active, status, first_run_id, last_run_id) "
        + "VALUES (#{ruleId}, #{hospCode}, #{groupKey}, #{cause}, #{priority}, 1, '미처리', #{firstRunId}, #{lastRunId})")
    void insertResult(CheckResult r);

    @Update("UPDATE check_result SET group_key = #{groupKey}, cause = #{cause}, priority = #{priority}, active = #{active}, "
        + "status = #{status}, memo = #{memo}, processed_by = #{processedBy}, processed_at = #{processedAt}, last_run_id = #{lastRunId} "
        + "WHERE rule_id = #{ruleId} AND hosp_code = #{hospCode}")
    void updateResult(CheckResult r);

    @Update("UPDATE check_result SET status = #{status}, memo = #{memo}, processed_by = #{by}, processed_at = NOW() "
        + "WHERE rule_id = #{rule} AND hosp_code = #{code}")
    int process(@Param("rule") String rule, @Param("code") String code, @Param("status") String status,
                @Param("memo") String memo, @Param("by") String by);

    @Insert("INSERT INTO check_run (trigger_text, version_id, run_by) VALUES (#{triggerText}, #{versionId}, #{runBy})")
    @Options(useGeneratedKeys = true, keyProperty = "runId")
    void insertRun(CheckRun run);

    @Update("UPDATE check_run SET cnt_new = #{cntNew}, cnt_keep = #{cntKeep}, cnt_reopen = #{cntReopen}, "
        + "cnt_resolved = #{cntResolved}, total_active = #{totalActive} WHERE run_id = #{runId}")
    void updateRun(CheckRun run);

    @Insert("INSERT INTO check_run_item (run_id, rule_id, hosp_code, kind) VALUES (#{runId}, #{ruleId}, #{hospCode}, #{kind})")
    void insertRunItem(RunItem item);

    @Select("SELECT r.*, v.base_date FROM check_run r LEFT JOIN std_version v ON v.version_id = r.version_id ORDER BY r.run_id DESC LIMIT 1")
    CheckRun lastRun();

    @Select("SELECT r.*, v.base_date FROM check_run r LEFT JOIN std_version v ON v.version_id = r.version_id ORDER BY r.run_id DESC LIMIT #{limit}")
    List<CheckRun> recentRuns(@Param("limit") int limit);

    @Select("SELECT i.*, h.ingredient, l.product_name FROM check_run_item i LEFT JOIN hosp_item h ON h.hosp_code = i.hosp_code "
        + "LEFT JOIN item_link l ON l.hosp_code = i.hosp_code WHERE i.run_id = #{runId} "
        + "ORDER BY FIELD(i.kind, '재발', '신규', '해소'), i.rule_id, i.hosp_code LIMIT #{limit}")
    List<RunItem> runItems(@Param("runId") long runId, @Param("limit") int limit);

    @Select("SELECT rule_id, COUNT(*) AS total, SUM(status = '미처리') AS open, "
        + "SUM(priority IN ('우선 검토', '공고 전')) AS priority, COUNT(DISTINCT group_key) AS `groups`, "
        + "COUNT(DISTINCT CASE WHEN status = '미처리' THEN group_key END) AS open_groups "
        + "FROM check_result WHERE active = 1 GROUP BY rule_id")
    List<RuleStat> ruleStats();

    List<WorkRow> workList(@Param("rule") String rule, @Param("priority") String priority, @Param("status") String status);

    List<MasterRow> masterSearch(@Param("q") String q, @Param("rule") String rule, @Param("link") String link,
                                 @Param("group") String group, @Param("toejang") boolean toejang,
                                 @Param("offset") int offset, @Param("limit") int limit);

    int masterCount(@Param("q") String q, @Param("rule") String rule, @Param("link") String link,
                    @Param("group") String group, @Param("toejang") boolean toejang);

    @Select("SELECT DISTINCT group_name FROM hosp_item WHERE group_name IS NOT NULL AND group_name <> '' ORDER BY group_name")
    List<String> groupNames();

    @Select("SELECT link_type, COUNT(*) FROM item_link GROUP BY link_type")
    List<java.util.Map<String, Object>> linkTypeCounts();

    @Select("SELECT COUNT(*) FROM item_link WHERE link_type NOT IN ('없음', '확인 필요')")
    int linkedCount();

    @Select("SELECT COUNT(*) FROM item_link WHERE cancel_before = 1 OR transfer_before = 1")
    int beforeNoticeCount();

    @Select("SELECT COUNT(*) FROM item_link WHERE cancel_before = 1")
    int cancelBeforeCount();

    @Select("SELECT COUNT(*) FROM item_link WHERE transfer_before = 1")
    int transferBeforeCount();
}

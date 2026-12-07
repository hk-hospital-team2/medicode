package com.medicode.stdcode;

import com.medicode.stdcode.StdModels.StdCompare;
import com.medicode.stdcode.StdModels.StdRow;
import com.medicode.stdcode.StdModels.StdVersion;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface StdMapper {

    @Select("SELECT * FROM std_version ORDER BY base_date DESC")
    List<StdVersion> versions();

    /** 점검 기준 = 기준일이 가장 늦은 버전. */
    @Select("SELECT * FROM std_version ORDER BY base_date DESC LIMIT 1")
    StdVersion current();

    @Select("SELECT * FROM std_version WHERE base_date < #{date} ORDER BY base_date DESC LIMIT 1")
    StdVersion previousOf(@Param("date") LocalDate date);

    @Select("SELECT * FROM std_version WHERE base_date = #{date}")
    StdVersion findByDate(@Param("date") LocalDate date);

    @Insert("INSERT INTO std_version (base_date, file_name, row_count, loaded_by) VALUES (#{baseDate}, #{fileName}, #{rowCount}, #{loadedBy})")
    @Options(useGeneratedKeys = true, keyProperty = "versionId")
    void insertVersion(StdVersion v);

    @Update("UPDATE std_version SET row_count = #{rowCount} WHERE version_id = #{versionId}")
    void updateRowCount(@Param("versionId") long versionId, @Param("rowCount") int rowCount);

    @Delete("DELETE FROM std_code WHERE version_id = #{versionId}")
    void deleteRows(@Param("versionId") long versionId);

    @Delete("DELETE FROM std_version WHERE version_id = #{versionId}")
    void deleteVersion(@Param("versionId") long versionId);

    List<StdRow> findByProductCodes(@Param("versionId") long versionId, @Param("codes") Collection<String> codes);

    List<StdRow> findByStd9(@Param("versionId") long versionId, @Param("codes") Collection<String> codes);

    List<StdRow> findByStd8(@Param("versionId") long versionId, @Param("codes") Collection<String> codes);

    /** 대표코드 4~12번째 자리로 찾기 (MDC-010 ②-1). */
    List<StdRow> findByRep9(@Param("versionId") long versionId, @Param("codes") Collection<String> codes);

    /** 13자리 표준코드로 찾기 (식약처 공지 대조). */
    List<StdRow> findByStdCodes(@Param("versionId") long versionId, @Param("codes") Collection<String> codes);

    List<StdRow> findByItemCodes(@Param("versionId") long versionId, @Param("codes") Collection<String> codes);

    List<StdRow> search(@Param("versionId") long versionId, @Param("q") String q, @Param("like") String like, @Param("limit") int limit);

    /** 두 버전 비교 (같은 표준코드 기준). */
    StdCompare compareCounts(@Param("oldId") long oldId, @Param("newId") long newId);

    /** 두 버전 사이에 취소·양도양수 종료·업체명이 바뀐 행의 제품코드·9자리 (병원 영향 계산용). */
    List<String> changedKeys(@Param("oldId") long oldId, @Param("newId") long newId);

    @Delete("DELETE FROM std_compare WHERE old_version_id = #{oldVersionId} AND new_version_id = #{newVersionId}")
    void deleteCompare(StdCompare c);

    @Insert("INSERT INTO std_compare (old_version_id, new_version_id, cnt_new, cnt_removed, cnt_common, cnt_cancel, cnt_transfer, cnt_company, cnt_any, hosp_affected) "
        + "VALUES (#{oldVersionId}, #{newVersionId}, #{cntNew}, #{cntRemoved}, #{cntCommon}, #{cntCancel}, #{cntTransfer}, #{cntCompany}, #{cntAny}, #{hospAffected})")
    void insertCompare(StdCompare c);

    @Select("SELECT c.*, o.base_date AS old_date, n.base_date AS new_date FROM std_compare c "
        + "JOIN std_version o ON o.version_id = c.old_version_id JOIN std_version n ON n.version_id = c.new_version_id "
        + "ORDER BY n.base_date DESC, o.base_date DESC LIMIT 1")
    StdCompare latestCompare();
}

package kr.medicode.stdcode;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 표준코드 판 적재·관리(MDC-003). 판 목록 SQL은 mapper/stdcode/StdLoadMapper.xml. */
@Mapper
public interface StdLoadMapper {

    @Select("SELECT COUNT(*) > 0 FROM std_code_version WHERE base_date = #{baseDate}")
    boolean existsBaseDate(@Param("baseDate") LocalDate baseDate);

    @Insert("""
            INSERT INTO std_code_version (base_date, file_name, loaded_by)
            VALUES (#{baseDate}, #{fileName}, (SELECT user_id FROM app_user WHERE login_id = #{loginId}))
            """)
    int insertVersion(@Param("baseDate") LocalDate baseDate, @Param("fileName") String fileName,
                      @Param("loginId") String loginId);

    @Select("SELECT version_id FROM std_code_version WHERE base_date = #{baseDate}")
    long findVersionId(@Param("baseDate") LocalDate baseDate);

    /** 배치 작성기가 쓰는 문장(StdLoadJob). std9·rep9·search_text·is_ended 는 DB 계산 열이라 넣지 않는다. */
    @Insert("""
            INSERT INTO std_code (version_id, std_code, rep_code, product_code, item_seq, product_name, company,
                                  company_norm, spec, special_class, cancel_date, transfer_end_date, raw_line)
            VALUES (#{versionId}, #{stdCode}, #{repCode}, #{productCode}, #{itemSeq}, #{productName}, #{company},
                    #{companyNorm}, #{spec}, #{specialClass}, #{cancelDate}, #{transferEndDate}, #{rawLine})
            """)
    int insertStdCode(StdCodeLoadRow row);

    @Update("""
            UPDATE std_code_version
               SET row_count = (SELECT COUNT(*) FROM std_code WHERE version_id = #{versionId}),
                   skipped_count = #{skipped}
             WHERE version_id = #{versionId}
            """)
    int finishVersion(@Param("versionId") long versionId, @Param("skipped") long skipped);

    /** 같은 작업(JobInstance)의 모든 실행에서 건너뛴 행 합계. [다시 실행]은 멈춘 곳부터 이어 하므로 앞 실행 몫도 더한다 */
    @Select("""
            SELECT COALESCE(SUM(s.FILTER_COUNT), 0)
              FROM BATCH_STEP_EXECUTION s
              JOIN BATCH_JOB_EXECUTION j ON j.JOB_EXECUTION_ID = s.JOB_EXECUTION_ID
             WHERE j.JOB_INSTANCE_ID = (SELECT JOB_INSTANCE_ID FROM BATCH_JOB_EXECUTION WHERE JOB_EXECUTION_ID = #{executionId})
            """)
    long skippedTotal(@Param("executionId") long executionId);

    @Select("SELECT version_id, base_date, row_count FROM std_code_version WHERE is_current = TRUE LIMIT 1")
    Optional<StdVersion> findCurrent();

    @Select("SELECT version_id, base_date, row_count FROM std_code_version WHERE version_id = #{versionId}")
    Optional<StdVersion> findVersion(@Param("versionId") long versionId);

    @Update("UPDATE std_code_version SET is_current = (version_id = #{versionId})")
    int makeCurrent(@Param("versionId") long versionId);

    List<StdVersionView> listVersions();

    /** 마지막 적재 작업의 상태(작업이 없으면 empty). */
    Optional<String> lastJobStatus(@Param("versionId") long versionId);
}

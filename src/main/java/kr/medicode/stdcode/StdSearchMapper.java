package kr.medicode.stdcode;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 표준코드 검색(MDC-005). 검색 조건 SQL은 mapper/stdcode/StdSearchMapper.xml. */
@Mapper
public interface StdSearchMapper {

    @Select("SELECT version_id, base_date, row_count FROM std_code_version WHERE is_current = TRUE LIMIT 1")
    Optional<StdVersion> findCurrentVersion();

    /** 조건에 맞는 행 수. digits = 숫자만 입력했으면 코드 앞자리 검색, 아니면 이름·업체 일부 검색. */
    long count(@Param("versionId") long versionId, @Param("q") String q, @Param("digits") boolean digits);

    List<StdSearchRow> search(@Param("versionId") long versionId, @Param("q") String q, @Param("digits") boolean digits,
                              @Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT s.std_id, s.version_id, v.base_date, s.std_code, s.rep_code, s.std9, s.product_code, s.item_seq,
                   s.product_name, s.company, s.spec, s.special_class, s.cancel_date, s.transfer_end_date
              FROM std_code s JOIN std_code_version v ON v.version_id = s.version_id
             WHERE s.std_id = #{stdId}
            """)
    Optional<StdCodeDetail> findDetail(@Param("stdId") long stdId);
}

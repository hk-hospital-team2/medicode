package kr.medicode.link;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 미연결 품목 후보 제시(MDC-011)용 조회. 읽기만 한다 */
@Mapper
public interface CandidateMapper {

    /** 후보를 찾을 품목: 지금 연결이 '연결 없음' */
    record Target(long itemId, String hospCode, String ingredient, String spec, String bidGroup, String insCode) {
    }

    /** 이미 연결된 품목의 병원 영문 성분명과 그 품목기준코드의 심평원 제품명(성분명 사전 학습용) */
    record Pair(String en, String ko) {
    }

    /** 표준코드 한 행(취소·양도양수 종료 안 된 것) */
    record Std(String stdCode, String productCode, String std9, String productName, String company, String spec) {
    }

    @Select("SELECT version_id FROM std_code_version WHERE is_current = TRUE LIMIT 1")
    Long currentVersionId();

    @Select("""
            SELECT h.item_id, h.hosp_code, h.ingredient, h.spec, h.bid_group, h.ins_code
              FROM hospital_item h
              JOIN item_link l ON l.item_id = h.item_id AND l.is_current = TRUE AND l.link_method = 'NONE'
             ORDER BY h.hosp_code
            """)
    List<Target> unlinked();

    @Select("""
            SELECT DISTINCT h.ingredient AS en, s.product_name AS ko
              FROM hospital_item h
              JOIN item_link l ON l.item_id = h.item_id AND l.is_current = TRUE
                               AND l.link_method IN ('PRODUCT', 'REP', 'PACK_OK', 'MANUAL') AND l.item_seq IS NOT NULL
              JOIN std_code s ON s.version_id = #{versionId} AND s.item_seq = l.item_seq
             WHERE h.ingredient IS NOT NULL
            """)
    List<Pair> linkedNames(@Param("versionId") long versionId);

    /** 제품명에 성분 한글명이 든 표준코드(현재 판, 취소·양도양수 종료 아닌 것). 한 번 훑어서 모든 품목 후보를 만든다 */
    @Select("""
            <script>
            SELECT std_code, product_code, std9, product_name, company, spec
              FROM std_code
             WHERE version_id = #{versionId} AND cancel_date IS NULL
               AND (transfer_end_date IS NULL OR transfer_end_date &gt;= '9999-01-01')
               AND (<foreach collection="terms" item="t" separator=" OR ">product_name LIKE CONCAT('%', #{t}, '%')</foreach>)
            </script>
            """)
    List<Std> byNameTerms(@Param("versionId") long versionId, @Param("terms") List<String> terms);
}

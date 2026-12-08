package kr.medicode.link;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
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

    /** 이 품목의 지금 연결이 '연결 없음'인지(후보를 셀 필요가 있는지) */
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    @Select("SELECT COUNT(*) FROM item_link WHERE item_id = #{itemId} AND is_current = TRUE AND link_method = 'NONE'")
    int countUnlinked(@Param("itemId") long itemId);

    /**
     * 후보 결과가 바뀔 수 있는 상태를 한 줄로(현재 판, 연결, 품목, 표준코드 행).
     * 모두 기본 키·인덱스로 바로 나오는 값이라 빠르다. 이 값이 같으면 지난번 후보를 그대로 쓴다.
     * 같은 트랜잭션 안에서도 MyBatis 캐시를 쓰지 않고 매번 DB에서 읽는다(그 사이 바뀐 연결을 놓치지 않게).
     */
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    @Select("""
            SELECT CONCAT_WS(':',
                   (SELECT version_id FROM std_code_version WHERE is_current = TRUE LIMIT 1),
                   (SELECT MAX(link_id) FROM item_link),
                   (SELECT COUNT(*) FROM item_link WHERE is_current = TRUE AND link_method = 'NONE'),
                   (SELECT COUNT(*) FROM hospital_item),
                   (SELECT MAX(merged_at) FROM hospital_item),
                   (SELECT MAX(std_id) FROM std_code))
            """)
    String stateKey();

    @Select("""
            SELECT h.item_id, h.hosp_code, h.ingredient, h.spec, h.bid_group, h.ins_code
              FROM hospital_item h
              JOIN item_link l ON l.item_id = h.item_id AND l.is_current = TRUE AND l.link_method = 'NONE'
             ORDER BY h.is_demo, h.hosp_code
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
               AND (transfer_end_date IS NULL OR transfer_end_date &gt; (SELECT base_date FROM std_code_version WHERE version_id = #{versionId}))
               AND (<foreach collection="terms" item="t" separator=" OR ">product_name LIKE CONCAT('%', #{t}, '%')</foreach>)
            </script>
            """)
    List<Std> byNameTerms(@Param("versionId") long versionId, @Param("terms") List<String> terms);
}

package kr.medicode.link;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 공급중단 품목의 대체 후보(같은 일반명코드의 다른 제품) 조회. 읽기만 한다 */
@Mapper
public interface AlternativeMapper {

    /** 원내 품목과 지금 쓰는 보험코드(연결이 있으면 그 코드, 없으면 내역서 값. 점검과 같은 규칙) */
    record Item(long itemId, String hospCode, String ingredient, String spec, String code, boolean demo) {
    }

    /** 표준코드 한 행. gnlCode 는 DB 계산 열 일반명코드 9자리(V20261208_0410, 형식이 다르면 null) */
    record Row(String stdCode, String productCode, String itemSeq, String productName, String company,
               String companyNorm, String spec, String gnlCode) {
    }

    @Select("SELECT version_id FROM std_code_version WHERE is_current = TRUE LIMIT 1")
    Long currentVersionId();

    @Select("""
            SELECT h.item_id, h.hosp_code, h.ingredient, h.spec, h.is_demo AS demo,
                   CASE WHEN l.link_method IS NOT NULL AND l.link_method <> 'NONE' THEN l.ins_code ELSE h.ins_code END AS code
              FROM hospital_item h
              LEFT JOIN item_link l ON l.item_id = h.item_id AND l.is_current = TRUE
             WHERE h.item_id = #{itemId}
            """)
    Optional<Item> item(@Param("itemId") long itemId);

    /** 이 보험코드에 맞는 현재 판 행(연결 규칙과 같게: 제품코드, 대표코드 9자리, 포장코드 9자리) */
    @Select("""
            SELECT std_code, product_code, item_seq, product_name, company, company_norm, spec, gnl_code
              FROM std_code
             WHERE version_id = #{versionId} AND (product_code = #{code} OR rep9 = #{code} OR std9 = #{code})
             ORDER BY CASE WHEN product_code = #{code} THEN 1 WHEN rep9 = #{code} THEN 2 ELSE 3 END, std_code
            """)
    List<Row> ownRows(@Param("versionId") long versionId, @Param("code") String code);

    /**
     * 일반명코드가 모양(pattern, LIKE)에 맞는 현재 판 행 중 취소·양도양수 종료 안 된 것. 정확한 칸 비교는 Java가 한다.
     * gnl_code(계산 열, ix_std_gnl)의 앞 네 자리로 색인을 탄다(V20261208_0410).
     */
    @Select("""
            SELECT std_code, product_code, item_seq, product_name, company, company_norm, spec, gnl_code
              FROM std_code
             WHERE version_id = #{versionId} AND cancel_date IS NULL
               AND (transfer_end_date IS NULL OR transfer_end_date > (SELECT base_date FROM std_code_version WHERE version_id = #{versionId}))
               AND gnl_code LIKE #{pattern}
            """)
    List<Row> byGnlPattern(@Param("versionId") long versionId, @Param("pattern") String pattern);

    /** 그중 지금 원내 품목이 연결해 쓰는 품목기준코드 */
    @Select("""
            <script>
            SELECT DISTINCT item_seq FROM item_link
             WHERE is_current = TRUE AND item_seq IN
             <foreach collection="seqs" item="s" open="(" separator="," close=")">#{s}</foreach>
            </script>
            """)
    List<String> usedSeqs(@Param("seqs") Collection<String> seqs);

    /** 그중 식약처 공급중단 공지에도 있는 품목기준코드(대체약까지 부족한 2차 수급 불안 확인) */
    @Select("""
            <script>
            SELECT DISTINCT item_seq FROM mfds_notice
             WHERE source = 'SUPPLY' AND item_seq IN
             <foreach collection="seqs" item="s" open="(" separator="," close=")">#{s}</foreach>
            </script>
            """)
    List<String> supplyStoppedSeqs(@Param("seqs") Collection<String> seqs);
}

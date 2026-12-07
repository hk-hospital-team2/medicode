package com.medicode.demo;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 가상 품목을 만들 때 쓸 실제 심평원 코드를 고른다.
 * 병원 품목이 이미 쓰는 코드는 빼서, 가상 품목이 실제 품목과 중복 후보(CHK-005)로 엮이지 않게 한다.
 */
@Mapper
public interface DemoMapper {

    String COLS = "SELECT product_code AS code, MIN(product_name) AS product_name, MIN(company) AS company, MIN(spec) AS spec, "
        + "MIN(special_mgmt) AS special_mgmt, MAX(cancel_date) AS cancel_date, MAX(transfer_end) AS transfer_end FROM std_code "
        + "WHERE version_id = #{v} AND product_code IS NOT NULL "
        + "AND product_code NOT IN (SELECT std_col FROM hosp_item WHERE std_col IS NOT NULL) "
        + "AND product_code NOT IN (SELECT to_code FROM link_override) "
        + "GROUP BY product_code HAVING ";
    String ALIVE = "SUM(IFNULL(cancel_date, '') <> '') = 0 AND SUM(transfer_end IS NOT NULL AND transfer_end NOT LIKE '9999%') = 0 ";
    String ORDER = "ORDER BY product_code LIMIT #{n}";

    /** 사용 중이고 특수관리 해당 없음, 규격에 숫자가 있는 제품. */
    @Select(COLS + ALIVE + "AND SUM(special_mgmt <> '해당사항없음') = 0 AND MIN(spec) REGEXP '[0-9]' " + ORDER)
    List<Pick> normal(@Param("v") long versionId, @Param("n") int n);

    /** 사용 중이고 모든 포장의 특수관리약품구분이 같은 값인 제품 (마약 · 한외마약포함). */
    @Select(COLS + ALIVE + "AND SUM(special_mgmt <> #{sp}) = 0 " + ORDER)
    List<Pick> special(@Param("v") long versionId, @Param("sp") String special, @Param("n") int n);

    /** 모든 포장에 취소일자가 있는 제품. */
    @Select(COLS + "SUM(IFNULL(cancel_date, '') = '') = 0 AND SUM(special_mgmt <> '해당사항없음') = 0 "
        + "AND SUM(transfer_end IS NOT NULL AND transfer_end NOT LIKE '9999%') = 0 " + ORDER)
    List<Pick> canceled(@Param("v") long versionId, @Param("n") int n);

    /** 모든 포장의 양도양수 종료일이 실제 날짜인 제품. */
    @Select(COLS + "SUM(transfer_end IS NULL OR transfer_end LIKE '9999%') = 0 AND SUM(IFNULL(cancel_date, '') <> '') = 0 "
        + "AND SUM(special_mgmt <> '해당사항없음') = 0 " + ORDER)
    List<Pick> transferred(@Param("v") long versionId, @Param("n") int n);

    /** 제품코드·대표코드로는 없고 포장 표준코드 4~12번째 자리로만 맞는 코드 (MDC-010 ②-2). */
    @Select("SELECT s.std9 AS code, s.product_name, s.company, s.spec, s.special_mgmt FROM std_code s "
        + "WHERE s.version_id = #{v} AND IFNULL(s.cancel_date, '') = '' AND (s.transfer_end IS NULL OR s.transfer_end LIKE '9999%') "
        + "AND s.special_mgmt = '해당사항없음' AND s.spec REGEXP '[0-9]' "
        + "AND s.std9 NOT IN (SELECT std_col FROM hosp_item WHERE std_col IS NOT NULL) "
        + "AND NOT EXISTS (SELECT 1 FROM std_code p WHERE p.version_id = #{v} AND p.product_code = s.std9) "
        + "AND NOT EXISTS (SELECT 1 FROM std_code r WHERE r.version_id = #{v} AND r.rep9 = s.std9) "
        + "AND NOT EXISTS (SELECT 1 FROM std_code o WHERE o.version_id = #{v} AND o.std9 = s.std9 "
        + "  AND (IFNULL(o.cancel_date, '') <> '' OR (o.transfer_end IS NOT NULL AND o.transfer_end NOT LIKE '9999%') OR o.company <> s.company)) "
        + "ORDER BY s.std9 LIMIT #{n}")
    List<Pick> packOnly(@Param("v") long versionId, @Param("n") int n);

    /** 제품코드·대표코드·포장 표준코드 어디에도 없는지 확인 (CHK-002 가상 코드가 실제로 비어 있는지). */
    @Select("SELECT COUNT(*) FROM std_code WHERE version_id = #{v} AND (product_code = #{c} OR rep9 = #{c} OR std9 = #{c})")
    int used(@Param("v") long versionId, @Param("c") String code);

    class Pick {
        public String code;
        public String productName;
        public String company;
        public String spec;
        public String specialMgmt;
        public String cancelDate;
        public String transferEnd;
    }
}

package com.medicode.link;

import com.medicode.stdcode.StdModels.StdRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 미연결 품목 후보 제시(MDC-011)용 조회. */
@Mapper
public interface CandidateMapper {

    /** 코드로 연결되지 않은 품목 (점검 결과의 연결 방식 '없음'). */
    @Select("SELECT hosp_code FROM item_link WHERE link_type = '없음' ORDER BY hosp_code")
    List<String> unlinkedCodes();

    @Select("SELECT COUNT(*) FROM item_link WHERE link_type = '없음'")
    int unlinkedCount();

    /** 이미 연결된 품목의 병원 영문 성분명과 연결된 심평원 제품명 (성분명 사전 학습용). */
    @Select("SELECT DISTINCT h.ingredient AS en, s.product_name AS ko FROM hosp_item h "
        + "JOIN item_link l ON l.hosp_code = h.hosp_code "
        + "JOIN std_code s ON s.version_id = l.version_id AND s.item_code = l.item_code "
        + "WHERE l.link_type NOT IN ('없음', '확인 필요') AND l.item_code IS NOT NULL AND h.ingredient IS NOT NULL")
    List<Pair> linkedNames();

    /** 제품명에 성분 한글명이 들어 있는 최신 표준코드 (취소되지 않은 것만). 한 번 훑어서 모든 품목 후보를 만든다. */
    @Select("<script>SELECT * FROM std_code WHERE version_id = #{versionId} AND COALESCE(cancel_date, '') = '' AND ("
        + "<foreach collection='terms' item='t' separator=' OR '>product_name LIKE CONCAT('%', #{t}, '%')</foreach>"
        + ")</script>")
    List<StdRow> byNameTerms(@Param("versionId") long versionId, @Param("terms") List<String> terms);

    class Pair {
        public String en;
        public String ko;
    }
}

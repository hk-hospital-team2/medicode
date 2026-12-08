package kr.medicode.external;

import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 급여 여부 조회(MDC-026)에 쓸 품목의 지금 보험코드 */
@Mapper
public interface ReimbursementMapper {
    record ItemCode(long itemId, String hospCode, String code) {
    }

    @Select("""
            SELECT h.item_id, h.hosp_code,
                   CASE WHEN l.link_method IS NOT NULL AND l.link_method <> 'NONE' THEN l.ins_code ELSE h.ins_code END AS code
              FROM hospital_item h
              LEFT JOIN item_link l ON l.item_id = h.item_id AND l.is_current = TRUE
             WHERE h.item_id = #{id}
            """)
    Optional<ItemCode> find(@Param("id") long itemId);
}

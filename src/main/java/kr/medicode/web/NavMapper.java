package kr.medicode.web;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 메뉴 숫자(통합 주황색 UI). 짧은 집계라 인터페이스에 SQL을 둔다.
 *  미처리 수는 대시보드 '미처리 검토 대상'과 같은 기준(대시보드 규칙만, CHK-005는 그룹 수)으로 센다. */
@Mapper
public interface NavMapper {

    @Select("""
            SELECT (SELECT COUNT(DISTINCT CASE WHEN r.count_by_group THEN CONCAT(c.rule_id, ':G', c.group_key)
                                                ELSE CONCAT('R', c.result_id) END)
                      FROM check_result c JOIN check_rule r ON r.rule_id = c.rule_id
                     WHERE c.status = 'OPEN' AND c.run_state <> 'RESOLVED' AND r.counts_in_dashboard) AS open_checks,
                   (SELECT COUNT(*) FROM hospital_item) AS items,
                   (SELECT COUNT(*) FROM link_proposal WHERE status = 'PENDING') AS pending,
                   (SELECT COUNT(*) FROM bid_notice WHERE notice_no NOT LIKE 'DEMO%') AS notices,
                   (SELECT MAX(bid_year) FROM bid_notice WHERE notice_no NOT LIKE 'DEMO%') AS bid_year
            """)
    NavCounts counts();
}

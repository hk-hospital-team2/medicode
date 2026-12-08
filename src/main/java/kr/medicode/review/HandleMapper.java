package kr.medicode.review;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import kr.medicode.review.HandleViews.Target;

/** 점검 결과 처리(MDC-020). SQL은 mapper/review/HandleMapper.xml. */
@Mapper
public interface HandleMapper {

    Optional<Target> find(@Param("resultId") long resultId);

    List<Target> findAll(@Param("ids") List<Long> resultIds);

    /** 같은 규칙·그룹의 해소되지 않은 대상 */
    List<Target> group(@Param("ruleId") String ruleId, @Param("groupKey") String groupKey);

    /** 미처리이고 해소되지 않은 대상만 바꾼다. 바뀐 행 수(0이면 그사이 누가 처리했거나 해소됨) */
    int handle(@Param("resultId") long resultId, @Param("status") String status, @Param("note") String note,
               @Param("userId") Long userId);

    int reopen(@Param("resultId") long resultId);

    @Select("SELECT user_id FROM app_user WHERE login_id = #{loginId}")
    Optional<Long> userId(@Param("loginId") String loginId);
}

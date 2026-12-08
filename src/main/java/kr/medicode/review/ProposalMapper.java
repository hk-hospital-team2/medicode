package kr.medicode.review;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import kr.medicode.review.ProposalViews.ItemTarget;
import kr.medicode.review.ProposalViews.ProposalRow;

/** 연결 변경 제안·승인(MDC-012). SQL은 mapper/review/ProposalMapper.xml. */
@Mapper
public interface ProposalMapper {

    /** item_link 쓰기 차례 잡기(V20261208_0900). 트랜잭션이 끝날 때까지 자동 연결·승인 중 하나만 돈다 */
    @Select("SELECT name FROM app_lock WHERE name = 'item_link' FOR UPDATE")
    String lockLinks();

    Optional<ItemTarget> item(@Param("itemId") long itemId);

    /**
     * 같은 품목 제안을 한 줄로 세운다(12-08 동시성 QA: 동시에 세 번 누르면 대기 제안이 셋 생김).
     * 거래의 첫 읽기여야 한다. 먼저 읽으면 그 시점 스냅샷에 묶여 앞 사람이 넣은 제안을 못 본다.
     */
    @Select("SELECT item_id FROM hospital_item WHERE item_id = #{itemId} FOR UPDATE")
    Optional<Long> lockItem(@Param("itemId") long itemId);

    /** 이 품목의 대기 제안(있으면 새 제안을 받지 않는다) */
    Optional<Long> pendingId(@Param("itemId") long itemId);

    /** 출발한 검토 대상이 어느 품목 것인지 */
    Optional<Long> resultItem(@Param("resultId") long resultId);

    int insert(@Param("itemId") long itemId, @Param("oldInsCode") String oldInsCode, @Param("newInsCode") String newInsCode,
               @Param("reason") String reason, @Param("sourceResultId") Long sourceResultId,
               @Param("proposedBy") long proposedBy);

    @Select("SELECT LAST_INSERT_ID()")
    long lastInsertId();

    Optional<ProposalRow> find(@Param("id") long id);

    List<ProposalRow> list(@Param("status") String status, @Param("login") String login);

    /** CSV 내보내기용: 개수 제한 없음. status 가 null 이면 모두 */
    List<ProposalRow> exportRows(@Param("status") String status);

    int savePrecheck(@Param("id") long id, @Param("json") String json);

    /** 대기이고 제안자가 아닐 때만. 바뀐 행 수 */
    int approve(@Param("id") long id, @Param("userId") long userId, @Param("json") String json);

    int reject(@Param("id") long id, @Param("userId") long userId, @Param("reason") String reason);

    /** 재점검 뒤 이 품목에 남은(해소되지 않은) 검토 대상 규칙 */
    List<String> activeRules(@Param("itemId") long itemId);

    int retireLink(@Param("itemId") long itemId);

    int insertLink(@Param("itemId") long itemId, @Param("versionId") long versionId, @Param("insCode") String insCode,
                   @Param("repCode") String repCode, @Param("itemSeq") String itemSeq, @Param("proposalId") long proposalId);

    /** 보험코드(제품·대표·포장 9자리)에 맞는 심평원 행의 일반명코드(주성분코드 9자리). 같은 성분인지 비교용 */
    @Select("""
            SELECT gnl_code FROM std_code WHERE version_id = #{versionId} AND product_code = #{code} AND gnl_code IS NOT NULL
            UNION SELECT gnl_code FROM std_code WHERE version_id = #{versionId} AND rep9 = #{code} AND gnl_code IS NOT NULL
            UNION SELECT gnl_code FROM std_code WHERE version_id = #{versionId} AND std9 = #{code} AND gnl_code IS NOT NULL""")
    List<String> gnlCodes(@Param("versionId") long versionId, @Param("code") String code);

    @Select("SELECT user_id FROM app_user WHERE login_id = #{loginId}")
    Optional<Long> userId(@Param("loginId") String loginId);
}

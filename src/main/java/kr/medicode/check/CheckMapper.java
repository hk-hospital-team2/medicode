package kr.medicode.check;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import kr.medicode.check.CheckRecords.Existing;
import kr.medicode.check.CheckRecords.StdRow;
import kr.medicode.check.CheckRecords.Subject;
import kr.medicode.check.CheckRecords.Version;
import kr.medicode.check.CheckViews.ResultRow;
import kr.medicode.check.CheckViews.RuleTab;
import kr.medicode.check.CheckViews.RunView;

/** 점검 실행·검토 대상(MDC-013~016, MDC-020 재점검 구분). SQL은 mapper/check/CheckMapper.xml. */
@Mapper
public interface CheckMapper {

    /** versionId 가 null 이면 현재 판 */
    Optional<Version> findVersion(@Param("versionId") Long versionId);

    List<Subject> subjects();

    /** 품목 보험코드에 맞는 표준코드 행(P 제품코드 / R 대표코드 가운데 / S 포장코드 가운데) */
    List<StdRow> linkedRows(@Param("versionId") long versionId);

    /** 같은 품목기준코드의 행(후속 제품 후보) */
    List<StdRow> rowsBySeq(@Param("versionId") long versionId, @Param("seqs") Collection<String> seqs);

    List<CheckRecords.BidCode> bidCodes();

    List<Existing> existing(@Param("rules") List<String> rules);

    int insertRun(@Param("trigger") String trigger, @Param("versionId") long versionId);

    long lastInsertId();

    /** 점검 실행·결과 기록을 차례로(app_lock 행 잠금, 트랜잭션이 끝나면 풀림) */
    @Select("SELECT name FROM app_lock WHERE name = 'check_run' FOR UPDATE")
    String lockChecks();

    int insertResult(@Param("runId") long runId, @Param("ruleId") String ruleId, @Param("itemId") long itemId,
                     @Param("groupKey") String groupKey, @Param("cause") String cause, @Param("detail") String detailJson,
                     @Param("flag") String flag, @Param("mfdsNoticeId") Long mfdsNoticeId);

    /** 다시 나온 검토 대상. reopen 이면 미처리로 되돌린다(재발) */
    int updateResult(@Param("resultId") long resultId, @Param("runId") long runId, @Param("cause") String cause,
                     @Param("detail") String detailJson, @Param("flag") String flag, @Param("state") String runState,
                     @Param("reopen") boolean reopen, @Param("mfdsNoticeId") Long mfdsNoticeId);

    int resolve(@Param("ids") List<Long> resultIds, @Param("runId") long runId);

    int finishRun(@Param("runId") long runId, @Param("newCnt") int newCnt, @Param("keepCnt") int keepCnt,
                  @Param("reopenCnt") int reopenCnt, @Param("resolvedCnt") int resolvedCnt);

    List<RuleTab> ruleTabs();

    /**
     * status: OPEN·DONE·EXCEPT 중 하나면 그 상태만, urgent 면 우선 검토만, oldest 면 처음 걸린 날이 이른 것부터, q 면 원내코드·성분명에 그 글자가 든 것만.
     * limit 가 null 이면 모두(CSV), 아니면 offset 부터 limit 건(화면 한 쪽)
     */
    List<ResultRow> results(@Param("ruleId") String ruleId, @Param("all") boolean includeResolved,
                            @Param("status") String status, @Param("urgent") boolean urgent, @Param("oldest") boolean oldest,
                            @Param("q") String q, @Param("offset") Integer offset, @Param("limit") Integer limit);

    /** results 와 같은 조건의 건수 */
    long resultCount(@Param("ruleId") String ruleId, @Param("all") boolean includeResolved,
                     @Param("status") String status, @Param("urgent") boolean urgent, @Param("q") String q);

    Optional<RunView> latestRun();

    /** 승인 대기 중인 연결 변경 제안(품목별 하나). 점검 목록에 '제안 #n 승인 대기'로 보여 같은 건을 또 제안하지 않게 한다 */
    @Select("SELECT item_id, MIN(proposal_id) AS proposal_id FROM link_proposal WHERE status = 'PENDING' GROUP BY item_id")
    List<CheckViews.PendingProposal> pendingProposals();
}

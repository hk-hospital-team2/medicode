package kr.medicode.external;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import kr.medicode.external.MfdsMatcher.Target;
import kr.medicode.external.MfdsViews.Fetch;
import kr.medicode.external.MfdsViews.Hit;
import kr.medicode.external.MfdsViews.StoredRow;

/** 식약처 수집(MDC-027). SQL은 mapper/external/MfdsMapper.xml. */
@Mapper
public interface MfdsMapper {

    /** 같은 (종류, 고유 값)이 이미 있으면 넣지 않는다. 넣었으면 1 */
    int insertIgnore(@Param("source") String source, @Param("noticeKey") String noticeKey, @Param("itemSeq") String itemSeq,
                     @Param("stdCode") String stdCode, @Param("productName") String productName,
                     @Param("company") String company, @Param("reason") String reason,
                     @Param("reportDate") LocalDate reportDate, @Param("rawJson") String rawJson,
                     @Param("fetchId") long fetchId);

    List<StoredRow> notices();

    /** source 가 null 이면 모두 */
    long countNotices(@Param("source") String source);

    long currentVersionCount();

    /** 원내 품목 쪽 대조 값(현재 판 기준). 현재 판이 없으면 표준코드 열은 비고 보험코드·연결 품목기준코드만 */
    List<Target> targets();

    int insertFetch(@Param("trigger") String trigger, @Param("requestedBy") String requestedBy);

    long lastInsertId();

    int finishFetch(@Param("fetchId") long fetchId, @Param("success") boolean success,
                    @Param("supplyTotal") Integer supplyTotal, @Param("recallTotal") Integer recallTotal,
                    @Param("inserted") Integer inserted, @Param("matchedItems") Integer matchedItems,
                    @Param("runId") Long runId, @Param("message") String message);

    Optional<Fetch> lastFetch(@Param("successOnly") boolean successOnly);

    List<Fetch> recentFetches(@Param("limit") int limit);

    List<MfdsViews.RunCount> runCounts(@Param("runIds") List<Long> runIds);

    List<MfdsViews.NewNotice> newNotices(@Param("fetchId") long fetchId, @Param("limit") int limit);

    /** 해소되지 않은 규칙(EXT-001·002) 원내 품목 수 */
    long countHits(@Param("ruleId") String ruleId);

    List<Hit> hits(@Param("ruleId") String ruleId, @Param("limit") int limit);
}

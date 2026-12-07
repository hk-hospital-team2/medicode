package kr.medicode.external;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import kr.medicode.external.MfdsRecords.Match;
import kr.medicode.external.MfdsRecords.Notice;
import kr.medicode.external.MfdsRecords.NoticeRow;

/** 식약처 수집(MDC-027). SQL은 mapper/external/MfdsMapper.xml. */
@Mapper
public interface MfdsMapper {

    /** 같은 (source, notice_key)는 다시 넣지 않는다(UK). 넣었으면 1 */
    int insertIgnore(@Param("n") Notice notice);

    /** 현재 판 기준으로 원내 품목에 걸린 공급중단 보고 */
    List<Match> supplyMatches();

    /** EXT-001 검토 대상 새로 넣기(원문 notice_id 를 함께 남김) */
    int insertExt(@Param("runId") long runId, @Param("itemId") long itemId, @Param("groupKey") String groupKey,
                  @Param("cause") String cause, @Param("detail") String detailJson, @Param("noticeId") long noticeId);

    int countNotices();

    int countOpenMatches();

    LocalDateTime lastSuccess();

    List<NoticeRow> recent();
}

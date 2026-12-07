package kr.medicode.external;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import kr.medicode.external.MfdsRecords.ItemCode;
import kr.medicode.external.MfdsRecords.Notice;
import kr.medicode.external.MfdsRecords.NoticeRaw;
import kr.medicode.external.MfdsRecords.NoticeRow;
import kr.medicode.external.MfdsRecords.StdRef;

/** 식약처 수집(MDC-027). SQL은 mapper/external/MfdsMapper.xml. */
@Mapper
public interface MfdsMapper {

    /** 같은 (source, notice_key)는 다시 넣지 않는다(UK). 넣었으면 1 */
    int insertIgnore(@Param("n") Notice notice);

    /** 원내 품목의 지금 9자리 보험코드(연결이 있으면 그 코드, 없으면 병원 내역서 값) */
    List<ItemCode> itemCodes();

    /** 저장된 공급중단 보고(대조 대상) */
    List<NoticeRaw> supplyNotices();

    /** 현재 판에서 표준코드로 찾은 행 */
    List<StdRef> stdByCodes(@Param("codes") Collection<String> codes);

    /** 현재 판에서 품목기준코드로 찾은 행 */
    List<StdRef> stdBySeq(@Param("seqs") Collection<String> seqs);

    /** EXT-001 검토 대상 새로 넣기(원문 notice_id 를 함께 남김) */
    int insertExt(@Param("runId") long runId, @Param("itemId") long itemId, @Param("groupKey") String groupKey,
                  @Param("cause") String cause, @Param("detail") String detailJson, @Param("noticeId") long noticeId);

    int countNotices();

    int countOpenMatches();

    LocalDateTime lastSuccess();

    List<NoticeRow> recent();
}

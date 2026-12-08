package kr.medicode.item;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import kr.medicode.audit.AuditViews;
import kr.medicode.item.ItemViews.CheckInfo;
import kr.medicode.item.ItemViews.HospitalInfo;
import kr.medicode.item.ItemViews.ItemFilter;
import kr.medicode.item.ItemViews.ItemRow;
import kr.medicode.item.ItemViews.LinkInfo;
import kr.medicode.item.ItemViews.NoticeInfo;
import kr.medicode.item.ItemViews.ProposalInfo;
import kr.medicode.item.ItemViews.StdInfo;

/** 품목 마스터 조회(MDC-008). 목록·상세 SQL은 mapper/item/ItemMapper.xml. */
@Mapper
public interface ItemMapper {

    @Select("SELECT version_id FROM std_code_version WHERE is_current = TRUE LIMIT 1")
    Optional<Long> currentVersionId();

    @Select("SELECT base_date FROM std_code_version WHERE version_id = #{versionId}")
    LocalDate baseDate(@Param("versionId") long versionId);

    @Select("SELECT DISTINCT bid_group FROM hospital_item WHERE bid_group IS NOT NULL ORDER BY bid_group")
    List<String> bidGroups();

    /** f.q 는 서비스가 LIKE 특수문자를 막아서 넘긴다. versionId 가 null 이면 제품명으로는 찾지 않는다 */
    long count(@Param("f") ItemFilter f, @Param("versionId") Long versionId);

    List<ItemRow> list(@Param("f") ItemFilter f, @Param("versionId") Long versionId, @Param("limit") int limit,
                       @Param("offset") int offset);

    Optional<HospitalInfo> hospital(@Param("itemId") long itemId);

    /** 품목의 보험코드에 맞는 표준코드 행(제품코드·대표코드·포장코드 모두). 서비스가 점검 엔진과 같은 순서로 하나만 고른다 */
    List<StdInfo> stdRows(@Param("versionId") long versionId, @Param("code") String code);

    List<LinkInfo> links(@Param("itemId") long itemId);

    List<CheckInfo> checks(@Param("itemId") long itemId);

    List<ProposalInfo> proposals(@Param("itemId") long itemId);

    List<NoticeInfo> notices(@Param("hospCode") String hospCode);

    /** 이 품목의 검토 대상 처리·연결 변경 제안·승인·반려 감사 기록(MDC-022 ③), 최근 것부터 */
    List<AuditViews.LogRow> audits(@Param("itemId") long itemId, @Param("limit") int limit);
}

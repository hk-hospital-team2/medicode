package kr.medicode.item;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 입찰 공고·내역서 행·병합(MDC-006·007). SQL은 mapper/item/BidMapper.xml. */
@Mapper
public interface BidMapper {

    @Select("SELECT COUNT(*) > 0 FROM bid_notice WHERE notice_no = #{noticeNo}")
    boolean existsNoticeNo(@Param("noticeNo") String noticeNo);

    int insertNotice(@Param("noticeNo") String noticeNo, @Param("postedDate") LocalDate postedDate,
                     @Param("kind") String kind, @Param("formType") String formType, @Param("fileName") String fileName,
                     @Param("rowCount") int rowCount, @Param("errorCount") int errorCount,
                     @Param("loginId") String loginId);

    @Select("SELECT notice_id FROM bid_notice WHERE notice_no = #{noticeNo}")
    long findNoticeId(@Param("noticeNo") String noticeNo);

    int insertItems(@Param("noticeId") long noticeId, @Param("rows") List<BidRow> rows);

    List<BidNotice> listNotices(@Param("year") Integer year);

    @Select("SELECT DISTINCT bid_year FROM bid_notice ORDER BY bid_year DESC")
    List<Integer> years();

    List<BidMergeSource> mergeSources(@Param("year") int year);

    /** 정기 본공고·퇴장방지 공고가 있는 연도(MDC-009). 시연용 발판 공고(글 번호 DEMO…)는 빼고 */
    @Select("SELECT DISTINCT bid_year FROM bid_notice WHERE kind IN ('REGULAR', 'EXIT') AND notice_no NOT LIKE 'DEMO%' "
            + "ORDER BY bid_year DESC")
    List<Integer> regularYears();

    /** 그해 정기입찰 목록: 원내코드마다 한 줄(MDC-009). SQL은 BidMapper.xml */
    List<YearDiff.YearRow> yearList(@Param("year") int year);

    @Select("SELECT hosp_code FROM hospital_item")
    List<String> hospCodes();

    int upsertItems(@Param("rows") List<HospitalItemRow> rows);

    @Select("SELECT COUNT(*) FROM hospital_item")
    int countHospitalItems();
}

package com.medicode.bid;

import com.medicode.bid.BidModels.BidNotice;
import com.medicode.bid.BidModels.BidRow;
import com.medicode.bid.BidModels.HospItem;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface BidMapper {

    @Select("SELECT * FROM bid_notice WHERE post_no = #{postNo}")
    BidNotice findNotice(@Param("postNo") String postNo);

    @Select("SELECT * FROM bid_notice ORDER BY notice_date, post_no")
    List<BidNotice> notices();

    @Select("SELECT MAX(notice_year) FROM bid_notice")
    Integer latestYear();

    @Insert("INSERT INTO bid_notice (post_no, kind, notice_date, notice_year, file_name, form_type, row_count, uploaded_by) "
        + "VALUES (#{postNo}, #{kind}, #{noticeDate}, #{noticeYear}, #{fileName}, #{formType}, #{rowCount}, #{uploadedBy})")
    @Options(useGeneratedKeys = true, keyProperty = "noticeId")
    void insertNotice(BidNotice n);

    @Delete("DELETE FROM bid_row WHERE notice_id = #{noticeId}")
    void deleteRows(@Param("noticeId") long noticeId);

    @Delete("DELETE FROM bid_notice WHERE notice_id = #{noticeId}")
    void deleteNotice(@Param("noticeId") long noticeId);

    @Update("UPDATE bid_notice SET new_codes = #{n} WHERE notice_id = #{noticeId}")
    void updateNewCodes(@Param("noticeId") long noticeId, @Param("n") int n);

    @Insert("INSERT INTO bid_row (notice_id, row_no, hosp_code, std_col, ingredient, spec, group_name, toejang, form_class, efficacy, "
        + "pay_type, unit, product_name, company, cand_codes, cand_companies) VALUES (#{noticeId}, #{rowNo}, #{hospCode}, #{stdCol}, "
        + "#{ingredient}, #{spec}, #{groupName}, #{toejang}, #{formClass}, #{efficacy}, #{payType}, #{unit}, #{productName}, #{company}, "
        + "#{candCodes}, #{candCompanies})")
    void insertRow(BidRow r);

    /** 공고일 → 공고 번호 → 행 순서. 병합할 때 처음 나온 값을 기준으로 쓴다. */
    @Select("SELECT r.*, n.notice_date, n.post_no, n.notice_year FROM bid_row r JOIN bid_notice n ON n.notice_id = r.notice_id "
        + "WHERE n.notice_year = #{year} ORDER BY n.notice_date, n.post_no, r.row_no")
    List<BidRow> rowsOfYear(@Param("year") int year);

    @Select("SELECT r.*, n.notice_date, n.post_no, n.notice_year FROM bid_row r JOIN bid_notice n ON n.notice_id = r.notice_id "
        + "ORDER BY n.notice_year, n.notice_date, n.post_no, r.row_no")
    List<BidRow> allRows();

    @Select("SELECT r.*, n.notice_date, n.post_no, n.notice_year FROM bid_row r JOIN bid_notice n ON n.notice_id = r.notice_id "
        + "WHERE r.hosp_code = #{code} ORDER BY n.notice_date, n.post_no")
    List<BidRow> rowsOfCode(@Param("code") String code);

    /** 공고 병합 품목만 지운다. 시연용 가상 품목(demo = 1)은 설정 화면에서 따로 넣고 뺀다. */
    @Delete("DELETE FROM hosp_item WHERE demo = 0")
    void clearItems();

    @Insert("INSERT INTO hosp_item (hosp_code, item_year, std_col, ingredient, spec, group_name, toejang, form_class, pay_type, "
        + "product_name, company, cand_codes, cand_companies, first_notice_id, first_notice_date, appear_count, demo) VALUES (#{hospCode}, #{itemYear}, "
        + "#{stdCol}, #{ingredient}, #{spec}, #{groupName}, #{toejang}, #{formClass}, #{payType}, #{productName}, #{company}, "
        + "#{candCodes}, #{candCompanies}, #{firstNoticeId}, #{firstNoticeDate}, #{appearCount}, #{demo})")
    void insertItem(HospItem item);

    @Select("SELECT COUNT(*) FROM hosp_item WHERE demo = 1")
    int demoCount();

    @Delete("DELETE FROM hosp_item WHERE demo = 1")
    int clearDemoItems();

    @Select("SELECT h.*, n.post_no AS first_post_no, n.kind AS first_kind FROM hosp_item h "
        + "LEFT JOIN bid_notice n ON n.notice_id = h.first_notice_id ORDER BY h.first_notice_date, n.post_no, h.hosp_code")
    List<HospItem> items();

    @Select("SELECT h.*, n.post_no AS first_post_no, n.kind AS first_kind FROM hosp_item h "
        + "LEFT JOIN bid_notice n ON n.notice_id = h.first_notice_id WHERE h.hosp_code = #{code}")
    HospItem item(@Param("code") String code);

    @Select("SELECT COUNT(*) FROM hosp_item")
    int itemCount();
}

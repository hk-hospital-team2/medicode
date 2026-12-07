package com.medicode.approval;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ProposalMapper {

    class Proposal {
        public Long proposalId;
        public String hospCode;
        public String fromCode;
        public String toCode;
        public String reason;
        public Long proposerId;
        public String proposerName;
        public LocalDateTime proposedAt;
        public String status;
        public Long decidedById;
        public String decidedBy;
        public LocalDateTime decidedAt;
        public String opinion;
        // 조회용
        public String ingredient;
        public String productName;
    }

    @Insert("INSERT INTO link_proposal (hosp_code, from_code, to_code, reason, proposer_id, proposer_name) "
        + "VALUES (#{hospCode}, #{fromCode}, #{toCode}, #{reason}, #{proposerId}, #{proposerName})")
    @Options(useGeneratedKeys = true, keyProperty = "proposalId")
    void insert(Proposal p);

    @Select("<script>SELECT p.*, h.ingredient, l.product_name FROM link_proposal p LEFT JOIN hosp_item h ON h.hosp_code = p.hosp_code "
        + "LEFT JOIN item_link l ON l.hosp_code = p.hosp_code <if test='status != null and status != \"\"'>WHERE p.status = #{status}</if> "
        + "ORDER BY p.proposal_id DESC</script>")
    List<Proposal> list(@Param("status") String status);

    @Select("SELECT p.*, h.ingredient, l.product_name FROM link_proposal p LEFT JOIN hosp_item h ON h.hosp_code = p.hosp_code "
        + "LEFT JOIN item_link l ON l.hosp_code = p.hosp_code WHERE p.proposal_id = #{id}")
    Proposal find(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM link_proposal WHERE hosp_code = #{code} AND status = '승인 대기'")
    int pendingOf(@Param("code") String code);

    @Select("SELECT COUNT(*) FROM link_proposal WHERE status = '승인 대기'")
    int pendingCount();

    @Update("UPDATE link_proposal SET status = #{status}, decided_by_id = #{decidedById}, decided_by = #{decidedBy}, "
        + "decided_at = NOW(), opinion = #{opinion} WHERE proposal_id = #{proposalId} AND status = '승인 대기'")
    int decide(Proposal p);

    @Select("SELECT p.*, h.ingredient, l.product_name FROM link_proposal p LEFT JOIN hosp_item h ON h.hosp_code = p.hosp_code "
        + "LEFT JOIN item_link l ON l.hosp_code = p.hosp_code WHERE p.status = '승인' ORDER BY p.decided_at DESC")
    List<Proposal> approved();
}

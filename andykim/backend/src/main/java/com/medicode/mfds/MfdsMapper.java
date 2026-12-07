package com.medicode.mfds;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MfdsMapper {

    class MfdsNotice {
        public Long id;
        public String noticeKey;
        public String kind;
        public String itemSeq;
        public String stdCode;
        public String itemName;
        public String company;
        public String reason;
        public String noticeDate;
        public LocalDateTime collectedAt;
        public int matched;
    }

    class Match {
        public Long noticeId;
        public String hospCode;
        public String matchBy;
        // 조회용
        public String kind;
        public String itemName;
        public String company;
        public String reason;
        public String noticeDate;
    }

    @Select("SELECT id FROM mfds_notice WHERE notice_key = #{key}")
    Long findIdByKey(@Param("key") String key);

    @Insert("INSERT INTO mfds_notice (notice_key, kind, item_seq, std_code, item_name, company, reason, notice_date) "
        + "VALUES (#{noticeKey}, #{kind}, #{itemSeq}, #{stdCode}, #{itemName}, #{company}, #{reason}, #{noticeDate})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(MfdsNotice n);

    @Select("SELECT n.*, (SELECT COUNT(*) FROM mfds_match m WHERE m.notice_id = n.id) AS matched FROM mfds_notice n "
        + "ORDER BY n.notice_date DESC, n.id DESC LIMIT #{limit}")
    List<MfdsNotice> recent(@Param("limit") int limit);

    @Select("SELECT * FROM mfds_notice")
    List<MfdsNotice> all();

    @Select("SELECT COUNT(*) FROM mfds_notice")
    int count();

    @Delete("DELETE FROM mfds_match")
    void clearMatches();

    @Insert("INSERT IGNORE INTO mfds_match (notice_id, hosp_code, match_by) VALUES (#{noticeId}, #{hospCode}, #{matchBy})")
    void insertMatch(Match m);

    @Select("SELECT * FROM mfds_match")
    List<Match> matches();

    @Select("SELECT m.*, n.kind, n.item_name, n.company, n.reason, n.notice_date FROM mfds_match m "
        + "JOIN mfds_notice n ON n.id = m.notice_id WHERE m.hosp_code = #{code} ORDER BY n.notice_date DESC")
    List<Match> matchesOf(@Param("code") String code);
}

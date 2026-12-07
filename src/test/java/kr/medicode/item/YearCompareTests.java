package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * 연도별 정기입찰 목록 비교(MDC-009). 가짜 2081·2082년 공고로 이어짐·빠짐·신규와 보험코드 바뀜을 센다. 끝나면 되돌린다.
 * <ul>
 *   <li>2081: 본공고 Y01(111111111)·Y02(222222222)·Y03, 퇴장방지 Y04, 추가 공고 Y09(목록 아님), 오류 행 Y08(목록 아님)</li>
 *   <li>2082: 본공고 Y01(그대로)·Y02(333333333로 바뀜)·Y04·Y05, 뒤 퇴장방지에도 Y04(늦은 공고 값)</li>
 * </ul>
 */
@MedicodeTest
@Transactional
class YearCompareTests {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    YearCompareService service;

    @Autowired
    BidMergeService merge;

    @Autowired
    MockMvc mvc;

    long notice(String no, String posted, String kind, int year) {
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) VALUES (?, ?, ?, ?, ?, ?)",
                no, posted, kind, "ADD".equals(kind) ? "ADHOC" : "REGULAR", year, no + ".xlsx");
        return jdbc.queryForObject("SELECT notice_id FROM bid_notice WHERE notice_no = ?", Long.class, no);
    }

    void item(long notice, int row, String hosp, String ins, boolean exit, String error) {
        jdbc.update("INSERT INTO bid_item (notice_id, row_no, hosp_code, ins_code, ingredient, spec, bid_group, is_exit_prevent, error_reason) "
                + "VALUES (?, ?, ?, ?, ?, '10mg', '시험그룹', ?, ?)", notice, row, hosp, ins, "성분" + hosp, exit, error);
    }

    @BeforeEach
    void data() {
        long a = notice("Y81A", "2081-04-02", "REGULAR", 2081);
        item(a, 1, "Y01", "111111111", false, null);
        item(a, 2, "Y02", "222222222", false, null);
        item(a, 3, "Y03", "444444444", false, null);
        item(a, 4, "Y08", null, false, "원내코드 오류");
        long e = notice("Y81E", "2081-04-02", "EXIT", 2081);
        item(e, 1, "Y04", "555555555", true, null);
        long add = notice("Y81D", "2081-06-01", "ADD", 2081);
        item(add, 1, "Y09", "666666666", false, null);

        long b = notice("Y82A", "2082-04-21", "REGULAR", 2082);
        item(b, 1, "Y01", "111111111", false, null);
        item(b, 2, "Y02", "333333333", false, null);
        item(b, 3, "Y04", "555555555", false, null);
        item(b, 4, "Y05", "777777777", false, null);
        long f = notice("Y82E", "2082-04-22", "EXIT", 2082);
        item(f, 1, "Y04", "555555555", true, null);
    }

    @Test
    void countsKeptGoneAddedAndCodeChanges() {
        YearDiff d = service.compare(2082, 2081);           // 순서를 거꾸로 줘도 이른 해가 이전
        assertThat(d.from()).isEqualTo(2081);
        assertThat(d.fromTotal()).isEqualTo(4);             // 추가 공고·오류 행은 목록이 아님
        assertThat(d.toTotal()).isEqualTo(4);
        assertThat(d.kept()).extracting(YearDiff.Kept::hospCode).containsExactly("Y01", "Y02", "Y04");
        assertThat(d.kept()).filteredOn(YearDiff.Kept::codeChanged).singleElement()
                .satisfies(k -> {
                    assertThat(k.before().insCode()).isEqualTo("222222222");
                    assertThat(k.after().insCode()).isEqualTo("333333333");
                });
        assertThat(d.gone()).extracting(YearDiff.YearRow::hospCode).containsExactly("Y03");
        assertThat(d.added()).extracting(YearDiff.YearRow::hospCode).containsExactly("Y05");
        // 같은 해 두 공고에 있으면 게시일이 늦은 공고(퇴장방지) 값
        assertThat(d.kept().get(2).after().noticeNo()).isEqualTo("Y82E");
        assertThat(d.kept().get(2).after().exitPrevent()).isTrue();
    }

    @Test
    void refusesSameYearOrYearWithoutRegularNotices() {
        assertThatThrownBy(() -> service.compare(2081, 2081))
                .isInstanceOf(BidException.class)
                .satisfies(e -> assertThat(((BidException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> service.compare(2079, 2081))
                .isInstanceOf(BidException.class)
                .satisfies(e -> assertThat(((BidException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void olderYearIsNotMergedIntoHospitalItems() {
        assertThatThrownBy(() -> merge.merge(2081))
                .isInstanceOf(BidException.class)
                .satisfies(e -> assertThat(((BidException) e).status()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM hospital_item WHERE hosp_code LIKE 'Y0%'", Integer.class)).isZero();
    }

    @Test
    void apiAndScreen() throws Exception {
        mvc.perform(get("/api/bids/year-diff").param("from", "2081").param("to", "2082").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.kept").value(3))
                .andExpect(jsonPath("$.counts.keptCodeChanged").value(1))
                .andExpect(jsonPath("$.counts.gone").value(1))
                .andExpect(jsonPath("$.counts.added").value(1))
                .andExpect(jsonPath("$.kept[1].codeChanged").value(true))
                .andExpect(jsonPath("$.gone[0].hospCode").value("Y03"));
        mvc.perform(get("/api/bids/year-diff").param("from", "2081").param("to", "2081").with(user("staff1").roles("STAFF")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/bids/year-diff").param("from", "2081").param("to", "2082").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isForbidden());

        mvc.perform(get("/bids/years").param("from", "2081").param("to", "2082").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("이어짐 중 보험코드 바뀜 1")))
                .andExpect(content().string(Matchers.containsString("333333333")));
        mvc.perform(get("/bids/years").param("from", "2081").param("to", "2082").param("tab", "gone")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("Y03")));
    }
}

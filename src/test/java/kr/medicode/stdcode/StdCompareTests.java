package kr.medicode.stdcode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/**
 * 두 판 비교 집계(MDC-004, T-08). 작은 가짜 판 두 개를 실제 적재 작업으로 넣고, 손으로 센 값과 맞춘다.
 * 적재 작업 때문에 @Transactional 을 쓰지 않고, 끝나면 2093~2094년 가짜 판과 가짜 원내 품목을 지운다.
 */
@MedicodeTest
class StdCompareTests {

    static final String OLD = "2093-01-31", NEW = "2094-01-31";

    @Autowired
    StdLoadService loader;

    @Autowired
    StdCompareService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @AfterEach
    void cleanUp() {
        String fake = "SELECT version_id FROM std_code_version WHERE base_date BETWEEN '2093-01-01' AND '2094-12-31'";
        jdbc.update("DELETE FROM std_compare WHERE from_version_id IN (" + fake + ") OR to_version_id IN (" + fake + ")");
        String runs = "SELECT run_id FROM check_run WHERE version_id IN (" + fake + ")";     // 판이 바뀌면 점검도 돈다
        jdbc.update("DELETE FROM check_result WHERE first_run_id IN (" + runs + ") OR last_run_id IN (" + runs + ")");
        jdbc.update("DELETE FROM check_run WHERE version_id IN (" + fake + ")");
        jdbc.update("DELETE FROM item_link WHERE version_id IN (" + fake + ")");
        jdbc.update("DELETE FROM hospital_item WHERE hosp_code LIKE 'TCMP%'");
        jdbc.update("DELETE FROM bid_notice WHERE notice_no = 'TCMP1'");
        jdbc.update("DELETE FROM std_code WHERE version_id IN (" + fake + ")");
        jdbc.update("DELETE FROM std_code_version WHERE base_date BETWEEN '2093-01-01' AND '2094-12-31'");
    }

    static String row(String name, String company, String rep, String std, String cancel, String transferEnd) {
        return StdCsvFormatTests.line(name, company, "199900001", rep, std, "", cancel, transferEnd, "해당사항없음");
    }

    static byte[] csv(List<String> rows) {
        return (StdCsvFormatTests.HEADER + "\r\n" + String.join("\r\n", rows) + "\r\n").getBytes(StdLoadTests.CP949);
    }

    /** 이전 판: A~F 6행 */
    static final List<String> OLD_ROWS = List.of(
            row("가", "(주)가짜제약", "8800100000000", "8800100000011", "", ""),   // A 업체명 표기만 바뀜
            row("나", "가짜제약", "8800100000000", "8800100000028", "", ""),       // B 새로 취소
            row("다", "가짜제약", "8800100000000", "8800100000035", "", ""),       // C 새로 양도양수 종료
            row("라", "가짜제약", "8800400000000", "8800100000042", "", ""),       // D 제거
            row("마", "다른제약", "8800100000000", "8800100000059", "", ""),       // E 업체 바뀜 + 취소(한 번만 셈)
            row("바", "가짜제약", "8800100000000", "8800100000066", "", ""));      // F 그대로

    static final List<String> NEW_ROWS = List.of(
            row("가", "가짜제약(주)", "8800100000000", "8800100000011", "", ""),
            row("나", "가짜제약", "8800100000000", "8800100000028", "2093-05-01", ""),
            row("다", "가짜제약", "8800100000000", "8800100000035", "", "2093-06-30"),
            row("마", "새업체", "8800100000000", "8800100000059", "2093-07-01", ""),
            row("바", "가짜제약", "8800100000000", "8800100000066", "", "9999-12-31"),   // 끝 없음은 바뀐 것이 아님
            row("사", "가짜제약", "8800100000000", "8800100000073", "", ""));           // G 신규

    long load(String baseDate, List<String> rows) throws IOException {
        StdLoadService.Ticket t = loader.prepare(new ByteArrayInputStream(csv(rows)), "fake.csv", LocalDate.parse(baseDate));
        return loader.run(t, "admin1").versionId();
    }

    /** 원내 품목 하나와 지금 연결을 만든다. */
    void linkedItem(String hospCode, long versionId, String insCode, String repCode, String method) {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM bid_notice WHERE notice_no = 'TCMP1'", Integer.class) == 0) {
            jdbc.update("""
                    INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                    VALUES ('TCMP1', '2093-01-01', 'REGULAR', 'REGULAR', 2093, '가짜.xlsx')""");
        }
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = 'TCMP1'), ?, TRUE)""", hospCode, insCode);
        jdbc.update("""
                INSERT INTO item_link (item_id, version_id, ins_code, link_method, rep_code)
                VALUES ((SELECT item_id FROM hospital_item WHERE hosp_code = ?), ?, ?, ?, ?)""",
                hospCode, versionId, insCode, method, repCode);
    }

    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void countsEachKindOnceAndComparesAutomaticallyAfterLoad() throws IOException {
        long oldId = load(OLD, OLD_ROWS);
        linkedItem("TCMP01", oldId, "010000002", null, "PRODUCT");          // B(취소)의 9자리 → 영향
        linkedItem("TCMP02", oldId, "010000006", null, "PRODUCT");          // F(그대로) → 영향 없음
        linkedItem("TCMP03", oldId, null, "8800400000000", "REP");          // D(제거)의 대표코드 → 영향
        linkedItem("TCMP04", oldId, "010000002", null, "NONE");             // 연결 안 됨 → 세지 않음

        StdLoadService.Ticket t = loader.prepare(new ByteArrayInputStream(csv(NEW_ROWS)), "fake.csv", LocalDate.parse(NEW));
        StdCompare c = loader.run(t, "admin1").compared();

        assertThat(c).isNotNull();
        assertThat(c.fromVersionId()).isEqualTo(oldId);
        assertThat(c.toVersionId()).isEqualTo(t.versionId());
        assertThat(c.added()).isEqualTo(1);                 // G
        assertThat(c.removed()).isEqualTo(1);               // D
        assertThat(c.cancelled()).isEqualTo(2);             // B, E
        assertThat(c.transferEnded()).isEqualTo(1);         // C
        assertThat(c.companyChanged()).isEqualTo(2);        // A, E
        assertThat(c.companyNormChanged()).isEqualTo(1);    // E
        assertThat(c.changedTotal()).isEqualTo(4);          // A, B, C, E
        assertThat(c.changedRatio()).isEqualByComparingTo(new BigDecimal("66.67"));   // 4 / 6
        assertThat(c.hospitalAffected()).isEqualTo(2);      // TCMP01, TCMP03

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'STD_COMPARE' AND target_id = ?",
                Integer.class, oldId + "-" + t.versionId())).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void comparingAgainInEitherOrderKeepsOneResult() throws IOException {
        long oldId = load(OLD, OLD_ROWS);
        long newId = load(NEW, NEW_ROWS);

        StdCompare again = service.compare(newId, oldId, null);   // 순서를 거꾸로 넣어도 이른 판이 이전 판
        assertThat(again.fromBaseDate()).isEqualTo(LocalDate.parse(OLD));
        assertThat(again.changedTotal()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM std_compare WHERE from_version_id = ? AND to_version_id = ?",
                Integer.class, oldId, newId)).isEqualTo(1);

        assertThatThrownBy(() -> service.compare(oldId, oldId, null))
                .isInstanceOf(StdLoadException.class)
                .satisfies(e -> assertThat(((StdLoadException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> service.compare(oldId, -1, null))
                .isInstanceOf(StdLoadException.class)
                .satisfies(e -> assertThat(((StdLoadException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    /**
     * 해마다 바뀐 데이터(MDC-003 ⑤): 지난 판을 나중에 올려도 앞뒤 판과 자동으로 비교돼, 기준일 순으로 이웃한 판끼리 이어진다.
     * 새 판(2094) → 지난 판(2093-01) → 가운데 판(2093-07) 순서로 올린다.
     */
    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void olderVersionsLoadedLaterStillChainYearByYear() throws Exception {
        long newId = load(NEW, NEW_ROWS);
        long oldId = load(OLD, OLD_ROWS);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM std_compare WHERE from_version_id = ? AND to_version_id = ?",
                Integer.class, oldId, newId)).isEqualTo(1);                    // 뒤 판과 비교됨
        assertThat(jdbc.queryForObject("SELECT is_current FROM std_code_version WHERE version_id = ?", Boolean.class, oldId))
                .isFalse();                                                      // 지난 판은 현재 판이 되지 않음

        long midId = load("2093-07-31", OLD_ROWS);
        List<StdYearStep> steps = service.yearSteps(loader.versions()).stream()
                .filter(s -> s.from().baseDate().getYear() >= 2093).toList();
        assertThat(steps).extracting(s -> s.from().versionId() + ">" + s.to().versionId())
                .containsExactly(oldId + ">" + midId, midId + ">" + newId);
        assertThat(steps).allSatisfy(s -> assertThat(s.compare()).isNotNull());
        assertThat(steps.get(0).compare().changedTotal()).isZero();            // 같은 행
        assertThat(steps.get(1).compare().changedTotal()).isEqualTo(4);
        assertThat(steps.get(0).days()).isEqualTo(181);

        mvc.perform(get("/std/versions").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("해마다 바뀐 데이터")))
                .andExpect(content().string(containsString("2093-07-31 → " + NEW)));
    }

    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void apiAndScreenShowTheResultForAdminsOnly() throws Exception {
        long oldId = load(OLD, OLD_ROWS);
        long newId = load(NEW, NEW_ROWS);
        String body = "{\"fromId\": " + oldId + ", \"toId\": " + newId + "}";

        mvc.perform(post("/api/std/compare").contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changedTotal").value(4))
                .andExpect(jsonPath("$.changedRatio").value(66.67))
                .andExpect(jsonPath("$.fromBaseDate").value(OLD));
        mvc.perform(post("/api/std/compare").contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/std/versions").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(OLD + " → " + NEW)))
                .andExpect(content().string(containsString("66.67%")));
    }

    /**
     * 판 관리 화면에서 "병원 영향 품목" 숫자를 누르면 어떤 품목이 무엇 때문에 걸렸는지 보인다(12-07 U-07).
     * 실제처럼 지금 연결은 새 판 기준으로 있고, 지난 판과 비교한다.
     */
    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void affectedCountOpensTheItemList() throws Exception {
        long oldId = load(OLD, OLD_ROWS);
        long newId = load(NEW, NEW_ROWS);
        linkedItem("TCMP01", newId, "010000002", null, "PRODUCT");          // B 취소
        linkedItem("TCMP02", newId, "010000006", null, "PRODUCT");          // F 그대로 → 목록에 없음
        linkedItem("TCMP03", newId, null, "8800400000000", "REP");          // D 제거
        linkedItem("TCMP04", newId, "010000002", null, "NONE");             // 연결 안 됨 → 목록에 없음
        linkedItem("TCMP05", newId, "010000001", null, "PRODUCT");          // A 업체명 표기만 → 흐리게 맨 뒤
        StdCompare c = service.compare(oldId, newId, "admin1");
        assertThat(c.hospitalAffected()).isEqualTo(3);

        String page = mvc.perform(get("/std/versions").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("/std/versions?affected=" + c.compareId() + "#affected");

        String list = mvc.perform(get("/std/versions").param("affected", String.valueOf(c.compareId()))
                        .with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(list).contains("병원 영향 품목", "TCMP01", "TCMP03", "TCMP05", "새 판에서 빠짐", "업체명 표기만 바뀜",
                        "먼저 볼 품목 2개", "지금 연결 기준 3개")
                .doesNotContain("TCMP02", "TCMP04", "집계할 때는");
        assertThat(list.indexOf("TCMP05")).isGreaterThan(list.indexOf("TCMP03"));   // 표기만 바뀐 것은 뒤로
    }
}

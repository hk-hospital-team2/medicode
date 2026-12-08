package kr.medicode.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/** CSV 내보내기(MDC-023): UTF-8 BOM, 코드 앞자리 0 보존, 수식처럼 시작하는 값 막기, 화면 조건 그대로, 감사 기록. 끝나면 되돌린다 */
@MedicodeTest
@Transactional
class ExportTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void itemsCsvKeepsLeadingZerosAndFilters() throws Exception {
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('T-EXP', '2026-04-21', 'REGULAR', 'REGULAR', 2026, 'export-test.xlsx')");
        Long notice = jdbc.queryForObject("SELECT notice_id FROM bid_notice WHERE notice_no = 'T-EXP'", Long.class);
        jdbc.update("INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, ingredient, spec, bid_group, is_demo) "
                + "VALUES ('EXP01', ?, '012345678', '=HYPERLINK(1)', '10mg', '시험그룹', TRUE), "
                + "('EXP02', ?, '023456789', '시험성분', '5mg', '다른그룹', TRUE)", notice, notice);

        byte[] body = mvc.perform(get("/export/items.csv").param("q", "EXP").param("bidGroup", "시험그룹")
                        .with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv; charset=UTF-8"))
                .andReturn().getResponse().getContentAsByteArray();
        String csv = new String(body, StandardCharsets.UTF_8);

        assertThat(csv).startsWith("﻿원내코드,");
        assertThat(csv).contains("\"=\"\"EXP01\"\"\"", "\"=\"\"012345678\"\"\"", "'=HYPERLINK(1)");
        assertThat(csv).doesNotContain("EXP02");            // 입찰그룹 조건이 그대로 적용
        assertThat(csv.lines().count()).isEqualTo(2);       // 머리줄 + 1행
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'CSV_EXPORT' AND target_type = 'ITEM'",
                Integer.class)).isPositive();
    }

    @Test
    void checksCsvHasHeaderEvenWhenEmpty() throws Exception {
        String csv = mvc.perform(get("/export/checks.csv").param("rule", "CHK-001").param("status", "DONE")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿규칙,원내코드,");
    }

    @Test
    void textCellsCannotBecomeFormulas() {
        assertThat(CsvExport.text("=1+1")).isEqualTo("'=1+1");
        assertThat(CsvExport.text("+82")).isEqualTo("'+82");
        assertThat(CsvExport.text("아세트아미노펜")).isEqualTo("아세트아미노펜");
        assertThat(CsvExport.code("012345678")).isEqualTo("=\"012345678\"");
        assertThat(CsvExport.code(null)).isEmpty();
        assertThat(CsvExport.time(java.time.LocalDateTime.of(2026, 12, 7, 15, 6, 42))).isEqualTo("2026-12-07 15:06:42");
        assertThat(CsvExport.time(null)).isEmpty();
    }
}

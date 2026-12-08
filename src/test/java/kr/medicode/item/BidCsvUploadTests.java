package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * 병원 약 목록 CSV 올리기(저장·병합·화면). 합성 CSV 3개와 정답표는 ImJongSeo/data/README.md 와 같다.
 * 시험 파일은 .gitignore 의 *.csv 규칙을 피하려고 resources 에서는 이름 끝에 .txt 가 붙어 있고, 올릴 때 쓰는 이름은 따로 넘긴다.
 */
@MedicodeTest
@Transactional
@WithMockUser(username = "staff1", roles = "STAFF")
class BidCsvUploadTests {

    @Autowired
    BidUploadService upload;

    @Autowired
    BidMergeService merge;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    static byte[] fixture(String name) throws IOException {
        try (InputStream in = BidCsvUploadTests.class.getResourceAsStream("/item/csv/" + name + ".txt")) {
            return in.readAllBytes();
        }
    }

    BidUploadResult up(byte[] file, String name) {
        return upload.upload(new ByteArrayInputStream(file), name, null, null, null);
    }

    @Test
    void uploadsCsvAndMergesAnswerKey() throws IOException {
        BidUploadResult a = up(fixture("2026-12-07_90001.csv"), "2026-12-07_90001.csv");
        assertThat(a.noticeNo()).isEqualTo("90001");
        assertThat(a.postedDate()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(a.formType()).isEqualTo("ADHOC");
        assertThat(a.kind()).isEqualTo("ADD");
        assertThat(a.rowCount()).isEqualTo(10);
        assertThat(a.errorCount()).isEqualTo(0);
        assertThat(jdbc.queryForObject("SELECT ins_code FROM bid_item WHERE notice_id = ? AND hosp_code = 'T0005'",
                String.class, a.noticeId())).isEqualTo("012345670");

        BidUploadResult b = up(fixture("2026-12-07_90002.csv"), "2026-12-07_90002.csv");
        assertThat(b.rowCount()).isEqualTo(2);
        assertThat(b.errorCount()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bid_item WHERE notice_id = ? AND error_reason IS NOT NULL",
                Integer.class, b.noticeId())).isEqualTo(5);

        BidUploadResult c = up(fixture("2026-12-07_90003.csv"), "2026-12-07_90003.csv");
        assertThat(c.rowCount()).isEqualTo(6);

        merge.merge(2026);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM hospital_item WHERE hosp_code LIKE 'T%' OR hosp_code LIKE 'E%' OR hosp_code LIKE 'K%'",
                Integer.class)).isEqualTo(18);                              // 10 + 2 + 6, 오류 행 5개는 빠진다
        assertThat(jdbc.queryForObject("SELECT spec FROM hospital_item WHERE hosp_code = 'K0002'", String.class))
                .isEqualTo("20ML");
    }

    @Test
    void sameCsvNoticeNoIsConflict() throws IOException {
        up(fixture("2026-12-07_90001.csv"), "2026-12-07_90001.csv");
        assertThatThrownBy(() -> up(fixture("2026-12-07_90001.csv"), "2026-12-07_90001.csv"))
                .isInstanceOf(BidException.class)
                .satisfies(e -> assertThat(((BidException) e).status()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'BID_UPLOAD' AND target_id = '90001'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void uppercaseCsvExtensionAndReorderedColumnsAreRead() {
        byte[] csv = "비고,성분명,원내코드\n메모,Test Ingredient Z,T0200\n".getBytes(StandardCharsets.UTF_8);
        BidUploadResult r = up(csv, "2026-12-08_90004.CSV");
        assertThat(r.noticeNo()).isEqualTo("90004");
        assertThat(r.postedDate()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(r.rowCount()).isEqualTo(1);
    }

    @Test
    void csvWithoutRequiredHeaderIsRejectedWith400() {
        byte[] csv = "코드,성분명\nT0200,Test Ingredient Z\n".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> up(csv, "2026-12-08_90005.csv"))
                .isInstanceOf(BidException.class)
                .satisfies(e -> {
                    assertThat(((BidException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(((BidException) e).reasons()).anyMatch(s -> s.contains("원내코드"));
                });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bid_notice WHERE notice_no = '90005'", Integer.class)).isZero();
    }

    /** 모든 행이 오류면 받지 않되, 어느 행을 왜 고쳐야 하는지 앞 몇 행을 함께 알려 준다(12-08 보안 입력 QA) */
    @Test
    void allRowsWrongTellsWhichRowsAndWhy() {
        String longName = "가".repeat(301);
        byte[] csv = ("원내코드,성분명\nT0300," + longName + "\nT0301T0301T0301,짧은 성분\n").getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> up(csv, "2026-12-08_90006.csv"))
                .isInstanceOf(BidException.class)
                .satisfies(e -> assertThat(((BidException) e).reasons())
                        .contains("읽을 품목 행이 없습니다.")
                        .anyMatch(s -> s.startsWith("2행: 값이 너무 깁니다"))
                        .anyMatch(s -> s.startsWith("3행: 원내코드가 12자를 넘습니다")));
    }

    @Test
    void guessesNoticeFromCsvFileName() {
        assertThat(BidUploadService.guess("2026-12-07_90001.csv"))
                .isEqualTo(new BidUploadService.Guess("90001", LocalDate.of(2026, 12, 7), "ADD"));
    }

    @Test
    void bidsPageOffersCsvWithColumnGuide() throws Exception {
        mvc.perform(get("/bids").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("accept=\".xlsx,.csv\"")))
                .andExpect(content().string(containsString("원내코드")))
                .andExpect(content().string(containsString("퇴장방지")));
    }

    @Test
    void csvUploadThroughScreenShowsRowErrors() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "2026-12-07_90002.csv", "text/csv",
                fixture("2026-12-07_90002.csv"));
        BidUploadResult r = (BidUploadResult) mvc.perform(multipart("/bids").file(file)
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("uploaded"))
                .andReturn().getFlashMap().get("uploaded");
        assertThat(r.rowCount()).isEqualTo(2);
        assertThat(r.errorCount()).isEqualTo(5);
        mvc.perform(get("/bids").param("year", "2026").flashAttr("uploaded", r).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("같은 파일 2행")))
                .andExpect(content().string(containsString("E0004ABCDEFG")));   // 12자로 자른 원내코드
    }

    @Test
    void apiCsvUploadReturns201() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "2026-12-07_90001.csv", "text/csv",
                fixture("2026-12-07_90001.csv"));
        mvc.perform(multipart("/api/bids").file(file).with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.noticeNo").value("90001"))
                .andExpect(jsonPath("$.rowCount").value(10))
                .andExpect(jsonPath("$.errorCount").value(0));
    }
}

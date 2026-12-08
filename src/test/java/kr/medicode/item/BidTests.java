package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * 입찰 내역서 올리기·병합(MDC-006·007, T-10·11). 병원 원본 대신 같은 모양의 작은 가짜 엑셀을 만들어 쓴다.
 * 정기형은 위 4줄 제목 + 5행 머리글, 그룹 요약·합계 줄이 섞여 있다. 수시형 하나는 '그룹' 열이 없어 한 칸 밀려 있다.
 */
@MedicodeTest
@Transactional
@WithMockUser(username = "staff1", roles = "STAFF")
class BidTests {

    static final String[] REGULAR_HEADER = {"그룹(입찰분류번호)", "No.", "입찰그룹명", "퇴장방지", "약품코드", "제형분류", "효능분류",
            "급여구분", "단독/복수", "표준코드", "성분명", "규격", "계약단위", "참고수량", "기초가", "그룹별 단가비율표\n(단가배분)",
            "그룹별 투찰가\n(그룹별 단가총액)", "품목별\n배분 단가", "입찰선정회사1", "제품코드1", "상한가1", "입찰선정회사2", "제품코드2", "상한가2"};
    static final String[] ADHOC_HEADER = {"그룹(입찰분류번호)", "No", "구분", "약품코드", "약품명", "제품명(한글)", "제품명(영문)",
            "전문/일반", "급여", "제약회사", "표준코드", "효능분류", "기준가", "주성분코드", "함량", "단위"};

    @Autowired
    BidUploadService upload;

    @Autowired
    BidMergeService merge;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    /** 셀 값: String 은 글자, Number 는 숫자 셀(엑셀이 코드 앞 0을 지운 경우를 흉내). */
    static byte[] xlsx(String[] header, boolean titleRows, Object[]... rows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("목록");
            int r = 0;
            if (titleRows) {
                s.createRow(r++).createCell(0).setCellValue("[붙임 3-1]");
                s.createRow(r++).createCell(0).setCellValue("의약품 입찰품목 내역서");
                r += 2;
            }
            Row h = s.createRow(r++);
            for (int i = 0; i < header.length; i++) {
                h.createCell(i).setCellValue(header[i]);
            }
            for (Object[] values : rows) {
                Row row = s.createRow(r++);
                for (int i = 0; i < values.length; i++) {
                    if (values[i] instanceof Number n) {
                        row.createCell(i).setCellValue(n.doubleValue());
                    } else if (values[i] != null) {
                        row.createCell(i).setCellValue(values[i].toString());
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    /** 정기형 한 줄: 그룹, No, 입찰그룹명, 퇴장방지, 약품코드, 제형, ... 표준코드(9번), 성분명, 규격, ... 제품코드1(19번), 제품코드2(22번) */
    static Object[] reg(Object group, String bidGroup, String exit, String hosp, Object ins, String ingredient, String spec,
                        Object cand1, Object cand2) {
        Object[] v = new Object[24];
        v[0] = group; v[1] = 1; v[2] = bidGroup; v[3] = exit; v[4] = hosp; v[5] = "경구약품"; v[9] = ins; v[10] = ingredient;
        v[11] = spec; v[19] = cand1; v[22] = cand2;
        v[18] = cand1 == null ? null : "(주)후보제약1"; v[21] = cand2 == null ? null : "후보제약2";
        return v;
    }

    static byte[] mainFile() throws IOException {
        return xlsx(REGULAR_HEADER, true,
                reg(1, "가짜그룹", null, "XTEST01", "653102471", "Fakeprofen 10mg/tab", "10MG/TAB", "653102471", 49805131),
                reg(1, "가짜그룹", "O", "XTEST02", 53102472, "Fakeprofen 20mg/tab", "20MG/TAB", null, null),  // 숫자 셀 8자리 → 0 붙임
                reg(2, "원료", null, "XTEST03", "없음", "가짜 원료", "1G", null, null),                     // 보험코드 없음 → 정상 행
                new Object[] {"1 요약"},                                                                   // 그룹 요약 줄 → 건너뜀
                reg(3, "가짜그룹", null, null, "653102499", "원내코드 빠진 약", "5MG", null, null),           // 오류: 원내코드 없음
                reg(3, "가짜그룹", null, "XTEST01", "653102471", "같은 원내코드", "10MG", null, null),        // 오류: 같은 파일에 또
                new Object[] {"총합계"});
    }

    static byte[] exitFile() throws IOException {
        return xlsx(REGULAR_HEADER, true,
                reg(9, "퇴장방지그룹", "O", "XTEST04", "640000011", "Fakemycin 1g/vial", "1G/VIA", null, null),
                reg(9, "퇴장방지그룹", "O", "XTEST05", "640000022", "Fakemycin 2g/vial", "2G/VIA", "640000099", "640000022"));
    }

    /** '그룹' 열이 없는 수시형(한 칸 밀림): 이미 있는 XTEST02 와 새 XTEST06 */
    static byte[] adhocShiftedFile() throws IOException {
        String[] header = java.util.Arrays.copyOfRange(ADHOC_HEADER, 1, ADHOC_HEADER.length);
        return xlsx(header, true,
                new Object[] {"계"},
                new Object[] {1, "일반약", "XTEST02", "Fakeprofen 20mg/cap(새 제형)", "가짜정", "Fake", "전문", "급여", "가짜제약",
                        "653109999", "[114]", 100, null, "20", "mg"},
                new Object[] {2, "항암제", "XTEST06", "Faketinib 5mg/cap", "가짜캡슐", "Fake", "전문", "급여", "가짜제약",
                        "653108888", "[421]", 100, null, "5", "mg"});
    }

    BidUploadResult up(byte[] file, String name, String no, String date, String kind) {
        return upload.upload(new ByteArrayInputStream(file), name, no, date == null ? null : LocalDate.parse(date), kind);
    }

    @Test
    void readsRegularFormKeepsCodesAsTextAndShowsErrorRows() throws IOException {
        BidUploadResult r = up(mainFile(), "2026_regular_main_99449.xlsx", null, "2091-04-21", null);

        assertThat(r.noticeNo()).isEqualTo("99449");                // 파일 이름에서
        assertThat(r.kind()).isEqualTo("REGULAR");
        assertThat(r.formType()).isEqualTo("REGULAR");
        assertThat(r.rowCount()).isEqualTo(3);
        assertThat(r.errorCount()).isEqualTo(2);
        assertThat(r.missingInsCode()).isEqualTo(1);
        assertThat(r.errors()).extracting(BidUploadResult.RowError::rowNo).containsExactly(10, 11);  // 엑셀 행 번호
        assertThat(r.errors().get(0).reason()).contains("원내코드");
        assertThat(r.errors().get(1).reason()).contains("6행");

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT hosp_code, ins_code_raw, ins_code, is_exit_prevent, cand_codes, company FROM bid_item WHERE notice_id = ? AND error_reason IS NULL ORDER BY row_no",
                r.noticeId());
        assertThat(rows.get(0)).containsEntry("ins_code", "653102471").containsEntry("cand_codes", "653102471,049805131")
                .containsEntry("company", "(주)후보제약1");                 // 보험코드와 같은 후보의 회사
        assertThat(rows.get(1)).containsEntry("ins_code_raw", "53102472").containsEntry("ins_code", "053102472")
                .containsEntry("is_exit_prevent", true).containsEntry("company", null);
        assertThat(rows.get(2)).containsEntry("ins_code_raw", "없음").containsEntry("ins_code", null);
        assertThat(jdbc.queryForObject("SELECT row_count FROM bid_notice WHERE notice_no = '99449'", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'BID_UPLOAD' AND target_id = '99449'",
                Integer.class)).isEqualTo(1);

        // 같은 글 번호는 다시 올릴 수 없다
        assertThatThrownBy(() -> up(mainFile(), "x.xlsx", "99449", "2091-04-21", "REGULAR"))
                .isInstanceOf(BidException.class)
                .satisfies(e -> assertThat(((BidException) e).status()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void wrongFormIsRejectedWithReasons() throws IOException {
        String[] noIngredient = REGULAR_HEADER.clone();
        noIngredient[10] = "성분";
        assertThatThrownBy(() -> up(xlsx(noIngredient, true, reg(1, "g", null, "X1", "653102471", "a", "b", null, null)),
                "f.xlsx", "99001", "2091-05-01", "ADD"))
                .isInstanceOf(BidException.class)
                .satisfies(e -> assertThat(((BidException) e).reasons()).isNotEmpty());

        assertThatThrownBy(() -> up("not excel".getBytes(StandardCharsets.UTF_8), "f.xlsx", "99002", "2091-05-01", "ADD"))
                .isInstanceOf(BidException.class)
                .hasMessageContaining("엑셀");
        assertThatThrownBy(() -> up(mainFile(), "no-number.xlsx", null, "2091-05-01", "ADD"))
                .hasMessageContaining("글 번호");
        assertThatThrownBy(() -> up(mainFile(), "2026_regular_main_99003.xlsx", null, null, null))
                .hasMessageContaining("게시일");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bid_notice WHERE notice_no LIKE '9900%'", Integer.class)).isZero();
    }

    @Test
    void mergesByHospitalCodeLaterNoticeWinsAndItemIdsStay() throws IOException {
        up(mainFile(), "2026_regular_main_99449.xlsx", null, "2091-04-21", null);
        up(exitFile(), "2026_regular_exit_99450.xlsx", null, "2091-04-21", null);

        assertThat(jdbc.queryForMap("SELECT cand_codes, company FROM bid_item WHERE hosp_code = 'XTEST05'"))
                .containsEntry("cand_codes", "640000099,640000022")
                .containsEntry("company", null);                            // 후보 1번이 이 코드가 아니면 비교하지 않음(I-19)
        BidMergeResult first = merge.merge(2091);
        assertThat(first.total()).isEqualTo(5);           // 정상 3 + 퇴장방지 2
        assertThat(first.inserted()).isEqualTo(5);
        long xtest02 = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'XTEST02'", Long.class);

        BidUploadResult add = up(adhocShiftedFile(), "2091-07-24_99868.xlsx", null, null, null);
        assertThat(add.formType()).isEqualTo("ADHOC");
        assertThat(add.kind()).isEqualTo("ADD");                       // 이름에 날짜 + 수시형 → 추가 공고
        assertThat(add.postedDate()).isEqualTo(LocalDate.of(2091, 7, 24));
        assertThat(add.rowCount()).isEqualTo(2);

        BidMergeResult second = merge.merge(2091);
        assertThat(second.total()).isEqualTo(6);
        assertThat(second.inserted()).isEqualTo(1);
        assertThat(second.updated()).isEqualTo(5);
        assertThat(second.byNotice()).extracting(BidMergeResult.NoticeMerge::noticeNo, BidMergeResult.NoticeMerge::rows,
                        BidMergeResult.NoticeMerge::newCodes, BidMergeResult.NoticeMerge::alreadyIn)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("99449", 3, 3, 0),
                        org.assertj.core.groups.Tuple.tuple("99450", 2, 2, 0),
                        org.assertj.core.groups.Tuple.tuple("99868", 2, 1, 1));

        Map<String, Object> x2 = jdbc.queryForMap("""
                SELECT h.item_id, h.appear_count, h.ins_code, h.ingredient, h.spec, h.form, h.bid_group, h.is_exit_prevent, h.company,
                       n.notice_no AS first_no
                  FROM hospital_item h JOIN bid_notice n ON n.notice_id = h.first_notice_id
                 WHERE h.hosp_code = 'XTEST02'""");
        assertThat(x2.get("item_id")).isEqualTo(xtest02);                 // 품목 번호 그대로
        assertThat(x2).containsEntry("appear_count", 2).containsEntry("first_no", "99449")
                .containsEntry("ins_code", "653109999")                      // 늦은 공고 값
                .containsEntry("ingredient", "Fakeprofen 20mg/cap(새 제형)")
                .containsEntry("spec", "20 mg")
                .containsEntry("form", "경구약품")                            // 수시형엔 제형 열이 없어 앞 공고 값
                .containsEntry("bid_group", "일반약")
                .containsEntry("is_exit_prevent", true)                     // 한 번이라도 퇴장방지
                .containsEntry("company", "가짜제약");                       // 수시형은 제약회사 열
        assertThat(jdbc.queryForObject("SELECT ins_code FROM hospital_item WHERE hosp_code = 'XTEST03'", String.class)).isNull();

        // 다시 병합해도 같다
        BidMergeResult again = merge.merge(2091);
        assertThat(again.total()).isEqualTo(6);
        assertThat(again.inserted()).isZero();

        // 이름에 날짜만 있고 정기형 양식이면 재입찰로 본다. 앞 공고에 다 있으므로 새 원내코드 없음
        BidUploadResult rebid = up(exitFile(), "2091-08-12_99552.xlsx", null, null, null);
        assertThat(rebid.kind()).isEqualTo("REBID");
        assertThat(merge.merge(2091).byNotice().get(3).newCodes()).isZero();
        assertThatThrownBy(() -> merge.merge(2089)).isInstanceOf(BidException.class);
    }

    @Test
    void screenAndApiForStaffAndAdminOnly() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "2026_regular_exit_99450.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", exitFile());
        mvc.perform(multipart("/api/bids").file(file).param("postedDate", "2091-04-21")
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.noticeNo").value("99450"))
                .andExpect(jsonPath("$.kind").value("EXIT"))
                .andExpect(jsonPath("$.rowCount").value(2));
        mvc.perform(post("/api/bids/merge").contentType(MediaType.APPLICATION_JSON).content("{\"year\": 2091}")
                        .with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.byNotice[0].newCodes").value(2));
        mvc.perform(get("/bids").param("year", "2091").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("99450")))
                .andExpect(content().string(containsString("정기 퇴장방지")));

        MockMultipartFile main = new MockMultipartFile("file", "main.xlsx", "application/octet-stream", mainFile());
        mvc.perform(multipart("/bids").file(main).param("noticeNo", "99449").param("postedDate", "2091-04-21")
                        .param("kind", "REGULAR").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("uploaded"));

        mvc.perform(get("/bids").with(user("approver1").roles("APPROVER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/bids/merge").contentType(MediaType.APPLICATION_JSON).content("{\"year\": 2091}")
                        .with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void guessesNoticeFromFileName() {
        assertThat(BidUploadService.guess("2026_regular_main_11449.xlsx"))
                .isEqualTo(new BidUploadService.Guess("11449", null, "REGULAR"));
        assertThat(BidUploadService.guess("C:\\down\\2026_regular_exit_11450.xlsx").kind()).isEqualTo("EXIT");
        assertThat(BidUploadService.guess("2026-06-05_11658.xlsx"))
                .isEqualTo(new BidUploadService.Guess("11658", LocalDate.of(2026, 6, 5), "ADD"));
        assertThat(BidExcelReader.insCode(" 53102471 ")).isEqualTo("053102471");
        assertThat(BidExcelReader.insCode("A03900711")).isNull();
        assertThat(BidExcelReader.insCode("５３１０２４７１")).isNull();   // 전각 숫자는 코드로 보지 않는다
    }

    /** 엑셀·CSV가 아닌 파일은 글 번호를 묻기 전에 파일 종류로 거절한다(12-07 흐름 점검 U-17, CSV는 BID-002 CSV 올리기가 받는다) */
    @Test
    void rejectsNonExcelFileBeforeAskingNoticeNumber() {
        assertThatThrownBy(() -> upload.upload(new ByteArrayInputStream(new byte[] {1, 2}), "std_code_20251031.pdf", null, null, null))
                .isInstanceOf(BidException.class).hasMessageContaining(".xlsx");
    }
}

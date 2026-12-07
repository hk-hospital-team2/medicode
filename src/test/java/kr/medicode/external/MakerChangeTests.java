package kr.medicode.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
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
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.check.CheckService;
import kr.medicode.external.MakerChangeViews.Summary;
import kr.medicode.external.MakerChangeViews.UploadResult;
import kr.medicode.link.LinkAutoService;
import kr.medicode.review.ProposalService;

/**
 * 제조사 변경 확인(MDC-021, T-25). 병원 안내 엑셀과 같은 모양(위 줄 '변경 후'·'변경 전' 묶음, 아래 줄 보험코드·약품명·제약회사)을
 * 작게 만들어 올리고, 발판 데이터(DEMO01~20)와 맞춰 본 판정·지금 상태를 확인한다.
 * <ul>
 *   <li>DEMO17 990000617 → 990000679: 병원 목록·입찰 후보(제품코드2) 둘 다 있음 → 연결 변경 필요 → 제안하면 제안 대기</li>
 *   <li>DEMO16 990000616 → 990000669: 병원 목록에만 있음 → 승인하면 새 코드로 연결됨</li>
 *   <li>123456789 → 990000101: 병원 목록에 없음(입찰 후보에는 있음)</li>
 *   <li>보험코드 12345: 저장하지 않고 까닭을 남김</li>
 * </ul>
 */
@MedicodeTest
@Transactional
class MakerChangeTests {

    static final String FILE = "2091-06-26_maker_change_test.xlsx";

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LinkAutoService link;

    @Autowired
    CheckService check;

    @Autowired
    MakerChangeService service;

    @Autowired
    ProposalService proposals;

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void data() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
        long versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2023-08-31'", Long.class);
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", versionId);
        link.run(versionId);
        check.run("MANUAL", versionId);
        as("staff1", "STAFF");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    static void as(String login, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    /** 병원 안내 파일 모양: 0줄 묶음 이름(병합 셀), 1줄 머리글, 2줄부터 자료. 보험코드 하나는 숫자 셀로 넣어 앞 0 보정을 본다 */
    static byte[] xlsx(String[]... rows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("제조사 변경");
            Row g = s.createRow(0);
            g.createCell(3).setCellValue("변경 후 (2091년 정기입찰 이후)");
            g.createCell(6).setCellValue("변경 전(2091년 정기입찰 이전)");
            s.addMergedRegion(new CellRangeAddress(0, 0, 3, 5));
            s.addMergedRegion(new CellRangeAddress(0, 0, 6, 8));
            String[] head = {"NO", "제형분류", "급여구분", "보험코드", "약품명(한글)", "제약회사", "보험코드", "약품명(한글)", "제약회사"};
            Row h = s.createRow(1);
            for (int i = 0; i < head.length; i++) {
                h.createCell(i).setCellValue(head[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = s.createRow(r + 2);
                for (int i = 0; i < rows[r].length; i++) {
                    String v = rows[r][i];
                    if (v != null && v.startsWith("#")) {
                        row.createCell(i).setCellValue(Double.parseDouble(v.substring(1)));
                    } else if (v != null) {
                        row.createCell(i).setCellValue(v);
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    static byte[] sample() throws IOException {
        return xlsx(
                new String[] {"1", "경구", "급여", "990000679", "새시연정", "새시연제약", "990000617", "시연정Q", "옛시연제약"},
                new String[] {"2", "경구", "급여", "990000669", "후속시연정", "후속제약", "990000616", "시연정P", "시연제약"},
                new String[] {"3", "경구", "급여", "#990000101", "시연정A", "시연제약", "123456789", "없는정", "없는제약"},
                new String[] {"4", "경구", "급여", "12345", "잘못된정", "시연제약", "990000101", "시연정A", "시연제약"});
    }

    Map<String, MakerChangeViews.Row> rowsByOld() {
        return service.list(FILE).stream().collect(Collectors.toMap(MakerChangeViews.Row::insCodeOld, Function.identity()));
    }

    /** T-25 올리기·판정·다시 올리기·지금 상태 */
    @Test
    void uploadJudgeAndFollowState() throws IOException {
        UploadResult u = service.upload(new ByteArrayInputStream(sample()), "C:\\fakepath\\" + FILE);
        assertThat(u.sourceFile()).isEqualTo(FILE);
        assertThat(u.total()).isEqualTo(3);
        assertThat(u.inserted()).isEqualTo(3);
        assertThat(u.inHospitalList()).isEqualTo(2);
        assertThat(u.inCandidates()).isEqualTo(2);
        assertThat(u.both()).isEqualTo(1);
        assertThat(u.problems()).singleElement().asString().contains("6행").contains("9자리");

        Map<String, MakerChangeViews.Row> rows = rowsByOld();
        MakerChangeViews.Row q = rows.get("990000617"), p = rows.get("990000616"), none = rows.get("123456789");
        assertThat(q.hospCodeOld()).isEqualTo("DEMO17");
        assertThat(q.inHospitalList()).isTrue();
        assertThat(q.inCandidates()).isTrue();
        assertThat(q.hospCodeNew()).isEqualTo("DEMO17");
        assertThat(q.productNew()).isEqualTo("새시연정");
        assertThat(q.companyOld()).isEqualTo("옛시연제약");
        assertThat(q.state()).isEqualTo("TODO");
        assertThat(p.inHospitalList()).isTrue();
        assertThat(p.inCandidates()).isFalse();
        assertThat(none.insCodeNew()).isEqualTo("990000101"); // 숫자 셀도 9자리 문자열로
        assertThat(none.inHospitalList()).isFalse();
        assertThat(none.inCandidates()).isTrue();
        assertThat(none.state()).isEqualTo("NOT_IN_LIST");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'MAKER_CHANGE_UPLOAD' AND target_id = ?",
                Integer.class, FILE)).isEqualTo(1);

        // 같은 파일을 다시 올려도 행은 늘지 않는다
        UploadResult again = service.upload(new ByteArrayInputStream(sample()), FILE);
        assertThat(again.inserted()).isZero();
        assertThat(again.alreadyIn()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM maker_change WHERE source_file = ?", Integer.class, FILE))
                .isEqualTo(3);

        // DEMO17 은 제안하면 제안 대기, DEMO16 은 승인하면 새 코드로 연결됨
        long pq = proposals.create(q.itemId(), "990000679", "제조사 변경 안내", null);
        long pp = proposals.create(p.itemId(), "990000669", "제조사 변경 안내", null);
        as("approver1", "APPROVER");
        proposals.approve(pp);
        rows = rowsByOld();
        assertThat(rows.get("990000617").state()).isEqualTo("PENDING");
        assertThat(rows.get("990000617").pendingProposalId()).isEqualTo(pq);
        assertThat(rows.get("990000616").state()).isEqualTo("APPLIED");
        Summary s = Summary.of(service.list(FILE));
        assertThat(List.of(s.todo(), s.pending(), s.applied())).containsExactly(0, 1, 1);

        // 병원이 내역서를 새 코드로 바꿔도 다시 판정하면 전에 찾은 원내코드로 지금 상태를 이어 본다
        jdbc.update("UPDATE hospital_item SET ins_code = '990000669' WHERE hosp_code = 'DEMO16'");
        as("staff1", "STAFF");
        assertThat(service.rejudge()).isEqualTo(3);
        MakerChangeViews.Row after = rowsByOld().get("990000616");
        assertThat(after.inHospitalList()).isFalse();
        assertThat(after.hospCodeOld()).isEqualTo("DEMO16");
        assertThat(after.state()).isEqualTo("APPLIED");
    }

    /** 잘못된 파일은 400, 승인자는 올릴 수 없고(403) 보기는 된다 */
    @Test
    void badFilesAndRoles() throws Exception {
        mvc.perform(multipart("/api/maker-changes").file(new MockMultipartFile("file", "a.xlsx", null,
                                "엑셀 아님".getBytes(StandardCharsets.UTF_8)))
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("xlsx")));
        mvc.perform(multipart("/api/maker-changes").file(new MockMultipartFile("file", "b.xlsx", null,
                                xlsx(new String[] {"1", "경구", "급여", "1", "x", "y", "2", "x", "y"})))
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.problems[0]").value(containsString("3행")));
        mvc.perform(multipart("/api/maker-changes").file(new MockMultipartFile("file", FILE, null, sample()))
                        .with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM maker_change", Integer.class)).isZero();

        mvc.perform(multipart("/api/maker-changes").file(new MockMultipartFile("file", FILE, null, sample()))
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.inHospitalList").value(2))
                .andExpect(jsonPath("$.inCandidates").value(2));
        mvc.perform(get("/api/maker-changes").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].insCodeOld").value("990000617"));
    }

    /** 화면: 담당자는 올리기·제안 링크, 승인자는 표만 본다 */
    @Test
    void screen() throws Exception {
        mvc.perform(multipart("/external/maker-changes").file(new MockMultipartFile("file", FILE, null, sample()))
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("uploaded"));
        mvc.perform(get("/external").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("올리고 대조")))
                .andExpect(content().string(containsString("연결 변경 제안")))
                .andExpect(content().string(containsString("newCode=990000679")))
                .andExpect(content().string(containsString("병원 목록에 없음")));
        mvc.perform(get("/external").param("state", "TODO").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("990000617")))
                .andExpect(content().string(not(containsString("123456789"))))
                .andExpect(content().string(not(containsString("올리고 대조"))))
                .andExpect(content().string(not(containsString("newCode="))));
        mvc.perform(post("/external/maker-changes/judge").with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/external").param("tab", "mfds").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("저장된 공급중단 보고")))   // 식약처 탭(MDC-027)
                .andExpect(content().string(not(containsString("지금 수집"))));   // 수집 버튼은 관리자만
    }
}

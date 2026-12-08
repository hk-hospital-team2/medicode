package kr.medicode.stdcode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/**
 * 표준코드 적재(MDC-003). 실제 Spring Batch 작업을 시험 DB에 돌린다.
 * Spring Batch는 트랜잭션 안에서 작업을 시작하지 않으므로 @Transactional 을 쓰지 않고, 끝나면 2095~2097년 가짜 판을 지운다.
 */
@MedicodeTest
@RecordApplicationEvents
class StdLoadTests {

    static final Charset CP949 = Charset.forName("MS949");

    @Autowired
    StdLoadService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @Autowired
    ApplicationEvents events;

    @AfterEach
    void cleanUp() {
        String fake = "SELECT version_id FROM std_code_version WHERE base_date BETWEEN '2095-01-01' AND '2097-12-31'";
        jdbc.update("DELETE FROM std_compare WHERE from_version_id IN (" + fake + ") OR to_version_id IN (" + fake + ")");
        String runs = "SELECT run_id FROM check_run WHERE version_id IN (" + fake + ")";     // 판이 바뀌면 점검도 돈다
        jdbc.update("DELETE FROM check_result WHERE first_run_id IN (" + runs + ") OR last_run_id IN (" + runs + ")");
        jdbc.update("DELETE FROM check_run WHERE version_id IN (" + fake + ")");
        jdbc.update("DELETE FROM std_code WHERE version_id IN (" + fake + ")");
        jdbc.update("DELETE FROM std_code_version WHERE base_date BETWEEN '2095-01-01' AND '2097-12-31'");
    }

    /** 가짜 CSV: 정상 3줄 + 표준코드가 틀린 1줄. */
    static byte[] fakeCsv(String header) {
        List<String> lines = new ArrayList<>();
        lines.add(header);
        lines.add(StdCsvFormatTests.line("가짜적재정", "(주)가짜제약", "199900001", "8800123400001", "8800123456781", "12345678", "", "", "해당사항없음"));
        lines.add(StdCsvFormatTests.line("가짜적재정(30정)", "(주)가짜제약", "199900001", "8800123400001", "8800123456798", "", "", "9999-12-31", "해당사항없음"));
        lines.add(StdCsvFormatTests.line("가짜취소주", "가짜바이오", "199900002", "8800222200001", "8800222222221", "022222222", "2096-03-02", "", "마약"));
        lines.add(StdCsvFormatTests.line("틀린줄", "가짜", "199900003", "8800333300001", "88003333", "", "", "", ""));
        return (String.join("\r\n", lines) + "\r\n").getBytes(CP949);
    }

    static byte[] fakeCsv() {
        return fakeCsv(StdCsvFormatTests.HEADER);
    }

    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void loadsCsvKeepsLeadingZerosAndBecomesCurrent() throws IOException {
        StdLoadService.Ticket t = service.prepare(new ByteArrayInputStream(fakeCsv()), "std_code_20970131.csv", null);
        assertThat(t.baseDate()).isEqualTo(LocalDate.of(2097, 1, 31));      // 파일 이름에서 기준일

        StdLoadService.Result r = service.run(t, "admin1");
        assertThat(r.status()).isEqualTo("COMPLETED");
        assertThat(r.written()).isEqualTo(3);
        assertThat(r.skipped()).isEqualTo(1);
        assertThat(r.madeCurrent()).isTrue();

        var v = jdbc.queryForMap("SELECT row_count, skipped_count, is_current, file_name FROM std_code_version WHERE version_id = ?",
                t.versionId());
        assertThat(v.get("row_count")).isEqualTo(3);
        assertThat(v.get("skipped_count")).isEqualTo(1);
        assertThat(v.get("is_current")).isEqualTo(true);
        assertThat(v.get("file_name")).isEqualTo("std_code_20970131.csv");

        var row = jdbc.queryForMap("SELECT product_code, std9, rep9, company_norm, raw_line FROM std_code WHERE std_code = '8800123456781' AND version_id = ?",
                t.versionId());
        assertThat(row.get("product_code")).isEqualTo("012345678");
        assertThat(row.get("std9")).isEqualTo("012345678");
        assertThat(row.get("rep9")).isEqualTo("012340000");
        assertThat(row.get("company_norm")).isEqualTo("가짜제약");
        assertThat((String) row.get("raw_line")).startsWith("가짜적재정,(주)가짜제약");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'STD_LOAD_DONE' AND target_id = ?",
                Integer.class, String.valueOf(t.versionId()))).isEqualTo(1);
        assertThat(events.stream(StdVersionActivatedEvent.class)).extracting(StdVersionActivatedEvent::versionId)
                .contains(t.versionId());

        // 같은 기준일은 다시 올릴 수 없다(409)
        assertThatThrownBy(() -> service.prepare(new ByteArrayInputStream(fakeCsv()), "again.csv", LocalDate.of(2097, 1, 31)))
                .isInstanceOf(StdLoadException.class)
                .satisfies(e -> assertThat(((StdLoadException) e).status()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void olderVersionDoesNotReplaceCurrentUntilChosen() throws IOException {
        StdLoadService.Ticket newer = service.prepare(new ByteArrayInputStream(fakeCsv()), "new.csv", LocalDate.of(2097, 6, 30));
        service.run(newer, "admin1");
        StdLoadService.Ticket older = service.prepare(new ByteArrayInputStream(fakeCsv()), "old.csv", LocalDate.of(2096, 6, 30));
        StdLoadService.Result r = service.run(older, "admin1");

        assertThat(r.madeCurrent()).isFalse();
        assertThat(currentVersionId()).isEqualTo(newer.versionId());

        service.makeCurrent(older.versionId());
        assertThat(currentVersionId()).isEqualTo(older.versionId());
    }

    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void differentHeaderStopsBeforeSavingAnything() {
        String wrong = StdCsvFormatTests.HEADER.replace("표준코드,", "표준 코드,");

        assertThatThrownBy(() -> service.prepare(new ByteArrayInputStream(fakeCsv(wrong)), "x.csv", LocalDate.of(2095, 1, 31)))
                .isInstanceOf(StdLoadException.class)
                .satisfies(e -> {
                    StdLoadException s = (StdLoadException) e;
                    assertThat(s.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(s.reasons()).anyMatch(m -> m.contains("표준 코드"));
                });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM std_code_version WHERE base_date = '2095-01-31'", Integer.class))
                .isZero();

        // UTF-8로 다시 저장한 파일도 적재하지 않는다
        byte[] utf8 = new String(fakeCsv(), CP949).getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service.prepare(new ByteArrayInputStream(utf8), "x.csv", LocalDate.of(2095, 2, 28)))
                .isInstanceOf(StdLoadException.class);
        assertThat(service.isRunning()).isFalse();
    }

    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void excelDamagedCodesStopBeforeSavingAnything() {
        // 엑셀에서 열었다 저장하면 13자리 코드가 숫자로 바뀌어 뒤 7자리가 0이 된다(8800123456781 → 8800120000000)
        List<String> lines = new ArrayList<>();
        lines.add(StdCsvFormatTests.HEADER);
        for (int i = 0; i < 4; i++) {
            lines.add(StdCsvFormatTests.line("망가진" + i, "(주)가짜제약", "19990000" + i, "8800120000000", "88001" + i + "0000000",
                    "", "", "", ""));
        }
        lines.add(StdCsvFormatTests.line("정상", "(주)가짜제약", "199900009", "8800123400001", "8800123456781", "", "", "", ""));
        byte[] damaged = (String.join("\r\n", lines) + "\r\n").getBytes(CP949);

        assertThatThrownBy(() -> service.prepare(new ByteArrayInputStream(damaged), "std_code_20950430.csv", null))
                .isInstanceOf(StdLoadException.class)
                .satisfies(e -> {
                    StdLoadException s = (StdLoadException) e;
                    assertThat(s.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(s.reasons()).anyMatch(m -> m.contains("5개 중 4개") && m.contains("원본 CSV"));
                });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM std_code_version WHERE base_date = '2095-04-30'", Integer.class))
                .isZero();
    }

    @Test
    void onlyAdminCanOpenVersionManagement() throws Exception {
        mvc.perform(get("/std/versions").with(user("staff1").roles("STAFF"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/std/versions").with(user("approver1").roles("APPROVER"))).andExpect(status().isForbidden());
        mvc.perform(get("/std/versions").with(user("admin1").roles("ADMIN"))).andExpect(status().isOk());
    }

    @Test
    void apiStartsLoadInBackgroundAndRefusesSameBaseDate() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "std_code_20950331.csv", "text/csv", fakeCsv());
        mvc.perform(multipart("/api/std/versions").file(file).with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.baseDate").value("2095-03-31"));

        long id = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2095-03-31'", Long.class);
        String state = null;
        for (int i = 0; i < 100 && !"COMPLETED".equals(state); i++) {
            Thread.sleep(200);
            state = service.versions().stream().filter(v -> v.versionId() == id).findFirst()
                    .map(StdVersionView::jobStatus).orElse(null);
        }
        assertThat(state).isEqualTo("COMPLETED");

        mvc.perform(multipart("/api/std/versions").file(file).with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isConflict());
        mvc.perform(multipart("/api/std/versions").file(file).with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    /** 가짜 CSV n줄. dupAt 번째 줄(1부터)의 표준코드를 1번째 줄과 같게 하면 그 줄이 든 묶음에서 적재가 실패한다(0이면 정상). */
    static byte[] manyLines(int n, int dupAt) {
        List<String> lines = new ArrayList<>();
        lines.add(StdCsvFormatTests.HEADER);
        for (int i = 1; i <= n; i++) {
            String std = "88009" + String.format("%08d", i == dupAt ? 1 : i);
            lines.add(StdCsvFormatTests.line("가짜다시정" + i, "가짜제약", "199900001", "8800900000000", std, "", "", "", "해당사항없음"));
        }
        return (String.join("\r\n", lines) + "\r\n").getBytes(CP949);
    }

    /**
     * HIST-004 작업 다시 실행: 1,200번째 줄에서 실패한 적재를, 앱이 꺼져 '적재 중'으로 남은 상태에서 다시 실행하면
     * 저장된 첫 1,000행 다음부터 이어서 넣고 끝난다(처음부터 다시 넣으면 같은 코드라 DB가 거부한다).
     */
    @Test
    @WithMockUser(username = "admin1", roles = "ADMIN")
    void failedLoadResumesWhereItStopped() throws Exception {
        StdLoadService.Ticket t = service.prepare(new ByteArrayInputStream(manyLines(1500, 1200)), "std_code_20950630.csv", null);
        StdLoadService.Result failed = service.run(t, "admin1");
        assertThat(failed.status()).isEqualTo("FAILED");
        assertThat(stdRows(t.versionId())).isEqualTo(StdLoadJob.CHUNK_SIZE);     // 첫 묶음만 들어감

        // 같은 기준일로 새로 올리는 것은 여전히 막힌다 → [다시 실행]이 유일한 길
        assertThatThrownBy(() -> service.prepare(new ByteArrayInputStream(fakeCsv()), "x.csv", LocalDate.of(2095, 6, 30)))
                .isInstanceOf(StdLoadException.class);

        // 앱이 적재 도중 꺼진 것처럼 기록을 '실행 중'으로 되돌린다
        jdbc.update("""
                UPDATE BATCH_JOB_EXECUTION SET STATUS = 'STARTED', EXIT_CODE = 'UNKNOWN', END_TIME = NULL
                 WHERE JOB_EXECUTION_ID = (SELECT MAX(JOB_EXECUTION_ID) FROM BATCH_JOB_EXECUTION_PARAMS
                                            WHERE PARAMETER_NAME = 'versionId' AND PARAMETER_VALUE = ?)""",
                String.valueOf(t.versionId()));
        jdbc.update("""
                UPDATE BATCH_STEP_EXECUTION SET STATUS = 'STARTED', EXIT_CODE = 'EXECUTING', END_TIME = NULL
                 WHERE JOB_EXECUTION_ID = (SELECT MAX(JOB_EXECUTION_ID) FROM BATCH_JOB_EXECUTION_PARAMS
                                            WHERE PARAMETER_NAME = 'versionId' AND PARAMETER_VALUE = ?)""",
                String.valueOf(t.versionId()));
        StdVersionView stuck = view(t.versionId());
        assertThat(stuck.jobStatus()).isEqualTo(StdVersionView.INTERRUPTED);   // '적재 중'으로 영영 막히지 않음
        assertThat(stuck.rerunnable()).isTrue();
        assertThat(stuck.loading()).isFalse();
        mvc.perform(get("/history").with(user("admin1").roles("ADMIN")))                 // 이력 화면 작업 기록에도 [다시 실행]
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/std/versions/" + t.versionId() + "/rerun?from=history")))
                .andExpect(content().string(containsString("앱이 적재 도중 꺼져 멈췄습니다")));

        // 고친 파일로 바꿔 두고 다시 실행
        java.nio.file.Files.write(t.file(), manyLines(1500, 0));
        StdLoadService.Ticket again = service.prepareRerun(t.versionId());
        StdLoadService.Result done = service.run(again, "admin1");

        assertThat(done.status()).isEqualTo("COMPLETED");
        assertThat(done.written()).isEqualTo(500);                              // 1,001번째 줄부터 이어서
        assertThat(stdRows(t.versionId())).isEqualTo(1500);
        assertThat(view(t.versionId()).rowCount()).isEqualTo(1500);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'STD_LOAD_RERUN' AND target_id = ?",
                Integer.class, String.valueOf(t.versionId()))).isEqualTo(1);

        // 끝난 판은 다시 실행하지 않는다
        assertThatThrownBy(() -> service.prepareRerun(t.versionId()))
                .isInstanceOf(StdLoadException.class)
                .satisfies(e -> assertThat(((StdLoadException) e).status()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(service.isRunning()).isFalse();
    }

    @Test
    void rerunApiChecksRoleAndVersion() throws Exception {
        mvc.perform(post("/api/std/versions/999999/rerun").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/std/versions/1/rerun").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());

        // 적재 작업 없이 SQL로 넣은 판(시연용 발판)은 [다시 실행]이 없고, API도 409
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count) VALUES ('2095-09-30', '발판.csv', 5)");
        long seeded = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2095-09-30'", Long.class);
        assertThat(view(seeded).rerunnable()).isFalse();
        mvc.perform(post("/api/std/versions/{id}/rerun", seeded).with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isConflict());
        assertThat(service.isRunning()).isFalse();
    }

    StdVersionView view(long versionId) {
        return service.versions().stream().filter(v -> v.versionId() == versionId).findFirst().orElseThrow();
    }

    int stdRows(long versionId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM std_code WHERE version_id = ?", Integer.class, versionId);
    }

    Long currentVersionId() {
        return jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE is_current = TRUE", Long.class);
    }

    /** 실행기가 일을 거절하면 run 의 finally 가 안 돌아 '적재 중' 잠금이 남았다. 이제 submit 이 푼다 */
    @Test
    void rejectedSubmitReleasesLoadLock() {
        ((java.util.concurrent.atomic.AtomicBoolean) org.springframework.test.util.ReflectionTestUtils.getField(service, "running"))
                .set(true);
        StdLoadService.Ticket t = new StdLoadService.Ticket(0, java.time.LocalDate.of(2091, 1, 1), java.nio.file.Path.of("x.csv"));
        assertThatThrownBy(() -> service.submit(r -> { throw new java.util.concurrent.RejectedExecutionException(); }, t, "admin1"))
                .isInstanceOf(java.util.concurrent.RejectedExecutionException.class);
        assertThat(service.isRunning()).isFalse();
    }
}

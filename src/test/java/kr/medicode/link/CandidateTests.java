package kr.medicode.link;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * 미연결 품목 후보 제시(MDC-011): 성분명 정규화·규격 비교·점수(김형준 버전 CandidateServiceTest 를 옮김)와,
 * 연결 없음 품목에 후보가 API·연결 탭·자동 연결 현황에 나오는지. 자동으로 연결하지 않는다.
 */
@MedicodeTest
@Transactional
class CandidateTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    CandidateService service;

    @Test
    void normalizesIngredients() {
        assertThat(CandidateService.keys("Sodium chloride 1g")).containsExactly("sodium chloride");
        assertThat(CandidateService.keys("(임대용)Peracetic Acid 875ml/btl")).containsExactly("peracetic acid", "peracetic");
        assertThat(CandidateService.keys("D-Mannitol 20% 100ml/bag")).containsExactly("mannitol");
        assertThat(CandidateService.keys("Carboxymethylcellulose Na 1G")).containsExactly("carboxymethylcellulose");
    }

    @Test
    void readsAmountsInOneUnit() {
        assertThat(CandidateService.amount("25KG/BOX")).containsExactly(25000, 1);
        assertThat(CandidateService.amount("875밀리리터")).containsExactly(875, 2);
        assertThat(CandidateService.amount("1L/BTL")).containsExactly(1000, 2);
        assertThat(CandidateService.amount("450그램")).containsExactly(450, 1);
    }

    @Test
    void learnsKoreanNamesAndRanks() {
        Map<String, Set<String>> learned = CandidateService.learn(
                List.of(new CandidateMapper.Pair("Potassium CHLOride(서방정) 600mg/tab", "케이콘틴서방정(염화칼륨)")));
        assertThat(learned.get("potassium chloride")).containsExactly("염화칼륨");
        assertThat(CandidateService.koreanTerms("Vaselin 1g", Map.of())).containsExactly("바셀린");
        assertThat(CandidateService.koreanTerms("Unknownium 1g", Map.of())).isEmpty();

        var it = new CandidateMapper.Target(1, "X", "Vaselin 1g", "450G/BTL", "원료약품", null);
        var c = CandidateService.rank(it, List.of("바셀린"), List.of(
                new CandidateMapper.Std("8806232000212", null, "232000212", "대봉백색바셀린(원료)", "업체", "450그램"),
                new CandidateMapper.Std("8800000000017", "600000001", "000000001", "어떤바셀린연고", "업체", "20그램"),
                new CandidateMapper.Std("8800000000024", null, "000000002", "취소안된다른약", "업체", "450그램")));
        assertThat(c).extracting(CandidateService.Candidate::code).containsExactly("232000212", "600000001");
        assertThat(c.get(0).score()).isEqualTo(110);    // 성분 50 + 규격 40 + 주성분 표기 10 + 원료 10
        assertThat(c.get(0).reasons().get(1)).startsWith("규격 같음");
        assertThat(c.get(0).strength()).isEqualTo("유력");                // 성분 + 규격
        assertThat(c.get(1).weak()).isEqualTo(c.get(1).score() < 65);
        assertThat(new CandidateService.Candidate("1", "1", "p", "c", "s", true, 50, List.of()).strength())
                .isEqualTo("이름만 비슷");                                 // 성분 이름만(U-15)
        assertThat(CandidateService.contains("빙초산(아세트산)", "아세트산")).isTrue();
        assertThat(CandidateService.contains("페라스텔원샷액(과아세트산액)", "아세트산")).isFalse();
    }

    @Test
    void unlinkedItemGetsCandidates() throws Exception {
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count, is_current) VALUES ('2093-08-31', 'fake.csv', 2, TRUE)");
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2093-08-31'", Long.class);
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, product_code, product_name, company, company_norm, spec, raw_line) VALUES
                (?, '8809300000016', '930000001', '가짜염화칼륨주15%', '가짜제약', '가짜제약', '20밀리리터', '가짜 줄'),
                (?, '8809300000023', '930000002', '가짜염화칼륨주15%', '가짜제약', '가짜제약', '100밀리리터', '가짜 줄')""", v, v);
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('T-CAND', '2093-04-21', 'REGULAR', 'REGULAR', 2093, 'cand.xlsx')");
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, ingredient, spec, is_demo)
                VALUES ('CAND01', (SELECT notice_id FROM bid_notice WHERE notice_no = 'T-CAND'), NULL,
                        'Potassium chloride 15% 20ml', '20ml/amp', TRUE)""");
        long item = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'CAND01'", Long.class);
        jdbc.update("INSERT INTO item_link (item_id, version_id, link_method) VALUES (?, ?, 'NONE')", item, v);

        mvc.perform(get("/api/items/{id}/candidates", item).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.terms[0]").value("염화칼륨"))
                .andExpect(jsonPath("$.candidates[0].code").value("930000001"))
                .andExpect(jsonPath("$.candidates[0].score").value(100))     // 성분 50 + 규격 40 + 농도 10
                .andExpect(jsonPath("$.candidates[0].strength").value("유력"))  // /app 후보 표의 판단 칸
                .andExpect(jsonPath("$.candidates[1].code").value("930000002"));
        mvc.perform(get("/items").param("id", String.valueOf(item)).param("tab", "link").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("이 코드로 제안")));
        mvc.perform(get("/links").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("가짜염화칼륨주15%")));
        assertThat(jdbc.queryForObject("SELECT link_method FROM item_link WHERE item_id = ? AND is_current = TRUE", String.class, item))
                .isEqualTo("NONE");                                       // 후보는 보여 주기만 한다

        mvc.perform(get("/api/items/{id}/candidates", 999999999L).with(user("staff1").roles("STAFF")))
                .andExpect(status().isNotFound());
    }

    /**
     * 후보 계산은 현재 판 30만 행을 훑어 3초쯤 걸린다(12-07 리허설). 상태가 그대로면 지난 결과를 다시 쓰고,
     * 연결이 바뀌면 다시 센다. 이미 연결된 품목은 후보를 세지 않는다(품목 화면 연결 탭이 빨라짐).
     */
    @Test
    void reusesCandidatesUntilLinksChange() {
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count, is_current) VALUES ('2093-09-30', 'fake.csv', 1, TRUE)");
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2093-09-30'", Long.class);
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, product_code, product_name, company, company_norm, spec, raw_line) VALUES
                (?, '8809300000030', '930000003', '가짜염화칼륨주15%', '가짜제약', '가짜제약', '20밀리리터', '가짜 줄')""", v);
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('T-CACHE', '2093-04-21', 'REGULAR', 'REGULAR', 2093, 'cache.xlsx')");
        long none1 = item("CACHE01", v, "NONE");
        long linked = item("CACHE02", v, "PRODUCT");

        List<CandidateService.Unlinked> first = service.unlinked();
        assertThat(first).extracting(u -> u.item().hospCode()).contains("CACHE01").doesNotContain("CACHE02");
        assertThat(service.unlinked()).isSameAs(first);                    // 그대로면 다시 세지 않음
        assertThat(service.of(none1)).isPresent();
        assertThat(service.of(linked)).isEmpty();                          // 연결된 품목은 후보 없음

        long none2 = item("CACHE03", v, "NONE");                           // 연결 없음 품목이 늘면 다시 셈
        assertThat(service.unlinked()).isNotSameAs(first)
                .extracting(u -> u.item().hospCode()).contains("CACHE01", "CACHE03");
        assertThat(service.of(none2)).isPresent();
    }

    private long item(String hospCode, long versionId, String method) {
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, ingredient, spec, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = 'T-CACHE'), NULL,
                        'Potassium chloride 15% 20ml', '20ml/amp', TRUE)""", hospCode);
        long id = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = ?", Long.class, hospCode);
        jdbc.update("INSERT INTO item_link (item_id, version_id, link_method) VALUES (?, ?, ?)", id, versionId, method);
        return id;
    }
}

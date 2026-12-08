package kr.medicode.link;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.link.AlternativeService.Alternative;

/**
 * 공급중단 품목의 대체 후보: 일반명코드가 같은 다른 제품(1순위)과 함량만 다른 제품(2순위)을 보여 주고,
 * 같은 제품의 다른 포장·취소된 코드·제형이 다른 제품은 빼는지. 원내 사용 중·공급중단 공지 표시도 본다.
 */
@MedicodeTest
@Transactional
class AlternativeTests {

    @Autowired
    AlternativeService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    /** 심평원 CSV 22열 한 줄(일반명코드는 13번째 칸) */
    static String raw(String name, String gnl) {
        List<String> f = new ArrayList<>(Collections.nCopies(22, ""));
        f.set(0, name);
        f.set(12, gnl);
        return String.join(",", f);
    }

    @Test
    void comparesIngredientForm() {
        assertThat(AlternativeService.sameIngredientForm("999902ATB", "999901ATB")).isTrue();   // 함량만 다름
        assertThat(AlternativeService.sameIngredientForm("999901ACH", "999901ATB")).isFalse();  // 제형 다름
        assertThat(AlternativeService.sameIngredientForm("999801ATB", "999901ATB")).isFalse();  // 성분 다름
    }

    /** DB 계산 열 gnl_code: 13번째 칸. 따옴표 안 쉼표는 칸을 나누지 않고, 9자리가 아니면 NULL */
    @Test
    void dbGnlColumnMatchesJavaParser() {
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, is_current) VALUES ('2093-01-31', 'g.csv', FALSE)");
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2093-01-31'", Long.class);
        std(v, "8800000000901", null, null, "\"가짜정, 10mg\"", "가짜", "999901ATB", null);
        std(v, "8800000000902", null, null, "가짜정", "가짜", "", null);
        assertThat(jdbc.queryForList("SELECT gnl_code FROM std_code WHERE version_id = ? ORDER BY std_code", String.class, v))
                .containsExactly("999901ATB", null);
    }

    void std(long v, String stdCode, String productCode, String seq, String name, String company, String gnl,
             String cancel) {
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, product_code, item_seq, product_name, company, company_norm,
                                      spec, cancel_date, raw_line)
                VALUES (?, ?, ?, ?, ?, ?, ?, '10정', ?, ?)""",
                v, stdCode, productCode, seq, name, company, company, cancel, raw(name, gnl));
    }

    long item(String hosp, String code) {
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, ingredient, spec, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = 'TALT1'), ?, 'Fakeprazole 10mg', '10T', TRUE)""",
                hosp, code);
        return jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = ?", Long.class, hosp);
    }

    @Test
    void findsSameIngredientProductsAndMarksThem() throws Exception {
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, is_current) VALUES ('2093-01-31', 't.csv', TRUE)");
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2093-01-31'", Long.class);
        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES ('TALT1', '2093-01-01', 'REGULAR', 'REGULAR', 2093, '가짜.xlsx')""");
        std(v, "8899990000011", "990000001", "T9001", "지금정10mg", "가업체", "999901ATB", null);
        std(v, "8899990000028", null, "T9001", "지금정10mg(소포장)", "가업체", "999901ATB", null);  // 같은 제품 다른 포장
        std(v, "8899990000035", "990000002", "T9002", "대체정10mg", "나업체", "999901ATB", null);
        std(v, "8899990000042", "990000003", "T9003", "대체정20mg", "다업체", "999902ATB", null);
        std(v, "8899990000059", "990000004", "T9004", "취소정10mg", "라업체", "999901ATB", "2092-01-01");
        std(v, "8899990000066", "990000005", "T9005", "캡슐10mg", "마업체", "999901ACH", null);

        long target = item("TALT-A", "990000001");
        long other = item("TALT-B", "990000003");
        jdbc.update("INSERT INTO item_link (item_id, version_id, ins_code, link_method, item_seq) VALUES (?, ?, '990000003', 'PRODUCT', 'T9003')",
                other, v);
        jdbc.update("""
                INSERT INTO mfds_notice (source, notice_key, item_seq, product_name, report_date, raw_json)
                VALUES ('SUPPLY', 'TALT-N1', 'T9002', '대체정10mg', '2093-01-15', '{}')""");

        AlternativeService.Result r = service.of(target).orElseThrow();
        assertThat(r.gnlCode()).isEqualTo("999901ATB");
        assertThat(r.alternatives()).extracting(Alternative::productName).containsExactly("대체정10mg", "대체정20mg");
        assertThat(r.alternatives()).extracting(Alternative::tier).containsExactly(1, 2);
        assertThat(r.alternatives().get(0).supplyStopped()).isTrue();     // 대체약도 공급중단 공지(2차 수급 불안)
        assertThat(r.alternatives().get(1).inHospital()).isTrue();        // 다른 원내코드가 이미 씀

        mvc.perform(get("/links/alternatives").param("item", String.valueOf(target)).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("성분·함량·제형 같음")))
                .andExpect(content().string(containsString("이 제품도 공급중단 공지")))
                .andExpect(content().string(containsString("원내 사용 중")))
                .andExpect(content().string(not(containsString("취소정10mg"))));
        mvc.perform(get("/links/alternatives").param("item", "-1").with(user("staff1").roles("STAFF")))
                .andExpect(status().isNotFound());

        // 일반명코드를 못 찾으면 까닭을 보여 준다
        long noCode = item("TALT-C", "990009999");
        assertThat(service.of(noCode).orElseThrow().message()).contains("일반명코드를 찾지 못했습니다");

        // ②-1 대표코드(4~12번째 자리)로만 맞는 보험코드도 같은 후보를 찾는다
        jdbc.update("UPDATE std_code SET rep_code = '8809900000061' WHERE version_id = ? AND std_code = '8899990000011'", v);
        long byRep = item("TALT-D", "990000006");
        assertThat(service.of(byRep).orElseThrow().alternatives()).extracting(Alternative::productName)
                .containsExactly("대체정10mg", "대체정20mg");
    }
}

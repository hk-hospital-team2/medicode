package kr.medicode.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import tools.jackson.databind.json.JsonMapper;

/**
 * 급여 여부 조회(MDC-026): 심평원 응답 읽기(JSON·XML·오류, 김형준 버전 PayParseTest 를 옮김)와,
 * 키가 없거나 9자리 코드가 없으면 값을 지어내지 않고 '확인할 수 없음'과 까닭만 주는지. 시험에서는 바깥 API를 부르지 않는다.
 */
@MedicodeTest
@Transactional
class ReimbursementTests {

    final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void readsJsonOne() {
        String body = "{\"response\":{\"header\":{\"resultCode\":\"00\",\"resultMsg\":\"NORMAL SERVICE.\"},"
                + "\"body\":{\"items\":{\"item\":{\"mdsCd\":\"076100120\",\"payTpNm\":\"급여\",\"mxCprc\":\"120\",\"adtStaDd\":\"20260101\"}},"
                + "\"totalCount\":1}}}";
        var rows = HiraClient.parse(body, json);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).payType()).isEqualTo("급여");
        assertThat(rows.get(0).maxPrice()).isEqualTo("120");
    }

    @Test
    void readsXmlManyLatestFirst() {
        String body = "<response><header><resultCode>00</resultCode></header><body><items>"
                + "<item><mdsCd>1</mdsCd><payTpNm>급여</payTpNm><adtStaDd>20250101</adtStaDd></item>"
                + "<item><mdsCd>1</mdsCd><payTpNm>삭제</payTpNm><adtStaDd>20260101</adtStaDd></item>"
                + "</items></body></response>";
        var rows = HiraClient.parse(body, json);
        assertThat(rows).extracting(HiraClient.PayRow::payType).containsExactly("삭제", "급여");
    }

    @Test
    void errorsBecomeGuidance() {
        String notRegistered = "{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE ERROR\","
                + "\"returnAuthMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\",\"returnReasonCode\":\"30\"}}}";
        assertThatThrownBy(() -> HiraClient.parse(notRegistered, json)).isInstanceOf(MfdsException.class)
                .hasMessageContaining("활용 신청");
        assertThatThrownBy(() -> HiraClient.parse("<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg>"
                + "<returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR</returnAuthMsg></cmmMsgHeader></OpenAPI_ServiceResponse>", json))
                .hasMessageContaining("활용 신청");
        assertThatThrownBy(() -> HiraClient.parse("", json)).isInstanceOf(MfdsException.class);
        assertThat(HiraClient.parse("{\"response\":{\"header\":{\"resultCode\":\"00\"},\"body\":{\"items\":\"\",\"totalCount\":0}}}",
                json)).isEmpty();
    }

    @Test
    void withoutKeyOrCodeSaysUnknown() throws Exception {
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('T-PAY', '2026-04-21', 'REGULAR', 'REGULAR', 2026, 'pay-test.xlsx')");
        Long notice = jdbc.queryForObject("SELECT notice_id FROM bid_notice WHERE notice_no = 'T-PAY'", Long.class);
        jdbc.update("INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, is_demo) VALUES "
                + "('PAY01', ?, '012345678', TRUE), ('PAY02', ?, NULL, TRUE)", notice, notice);
        Long withCode = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'PAY01'", Long.class);
        Long noCode = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'PAY02'", Long.class);

        mvc.perform(get("/api/items/{id}/reimbursement", withCode).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.code").value("012345678"))
                .andExpect(jsonPath("$.rows").isEmpty());
        mvc.perform(get("/api/items/{id}/reimbursement", noCode).with(user("staff1").roles("STAFF")))
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("9자리")));
        mvc.perform(get("/api/items/{id}/reimbursement", 999999999L).with(user("staff1").roles("STAFF")))
                .andExpect(status().isNotFound());
    }
}

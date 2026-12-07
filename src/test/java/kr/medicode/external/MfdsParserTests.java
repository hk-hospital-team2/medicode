package kr.medicode.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import kr.medicode.external.MfdsRecords.Page;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공급중단 응답 읽기(MDC-027, T-29). 포털 문서의 출력결과 필드 이름으로 직접 만든 가짜 응답만 쓴다(DB 필요 없음).
 * 실제 응답으로 확인한 것이 아니므로 items 를 배열로 주는 경우와 item 으로 한 번 더 싸는 경우를 모두 본다.
 */
class MfdsParserTests {

    static final JsonMapper JSON = JsonMapper.builder().build();

    static String item(String seq, String edi, String stage) {
        return """
                {"REPORT_PGS_CODE":"%s","SUSPEND_REPORT_SEQ":%s,"ENTP_NAME":"시연제약","ITEM_SEQ":"202390001",
                 "ITEM_NAME":"시연정A 10밀리그램","EDI_CODE":%s,"LAST_SUPPLY_DATE":"20261120","SUSPEND_DATE":"20261201",
                 "SUSPEND_REASON":"시연용 사유","REPORT_DATE":"20261201"}
                """.formatted(stage, seq == null ? "null" : "\"" + seq + "\"", edi == null ? "null" : "\"" + edi + "\"");
    }

    static String page(int total, String items) {
        return """
                {"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
                 "body":{"pageNo":1,"totalCount":%d,"numOfRows":100,"items":%s}}
                """.formatted(total, items);
    }

    @Test
    void 필드를_읽고_취하_삭제_보고번호없음은_건너뛴다() {
        Page p = MfdsParser.parse(JSON, page(4, "[" + item("T1", "8809900001011", "처리완료") + ","
                + item("T2", "8809900001021", "취하") + "," + item("T3", "8809900001031", "삭제") + ","
                + item(null, "8809900001041", "처리완료") + "]"));
        assertThat(p.totalCount()).isEqualTo(4);
        assertThat(p.skipped()).isEqualTo(3);
        assertThat(p.notices()).hasSize(1);
        var n = p.notices().get(0);
        assertThat(n.key()).isEqualTo("T1");
        assertThat(n.stdCode()).isEqualTo("8809900001011");
        assertThat(n.itemSeq()).isEqualTo("202390001");
        assertThat(n.company()).isEqualTo("시연제약");
        assertThat(n.reportDate()).hasToString("2026-12-01");
        assertThat(n.rawJson()).contains("SUSPEND_REPORT_SEQ").contains("T1");
    }

    @Test
    void item으로_싸인_응답과_하나뿐인_응답도_읽는다() {
        assertThat(MfdsParser.parse(JSON, page(2, "{\"item\":[" + item("T1", "8809900001011", "처리완료") + ","
                + item("T2", "8809900001021", "처리완료") + "]}")).notices()).hasSize(2);
        assertThat(MfdsParser.parse(JSON, page(2, "[{\"item\":" + item("T1", "8809900001011", "처리완료") + "},{\"item\":"
                + item("T2", "8809900001021", "처리완료") + "}]")).notices()).hasSize(2);
        assertThat(MfdsParser.parse(JSON, page(1, "{\"item\":" + item("T1", "8809900001011", "처리완료") + "}")).notices())
                .hasSize(1);
    }

    @Test
    void 표준코드가_13자리_숫자가_아니면_비워_저장한다() {
        var p = MfdsParser.parse(JSON, page(1, "[" + item("T1", "ABC", "처리완료") + "]"));
        assertThat(p.notices().get(0).stdCode()).isNull();
    }

    @Test
    void 결과_없음은_빈_목록() {
        assertThat(MfdsParser.parse(JSON, page(0, "\"\"")).notices()).isEmpty();
        assertThat(MfdsParser.parse(JSON, "{\"header\":{\"resultCode\":\"00\"},\"body\":{\"totalCount\":0}}").notices()).isEmpty();
    }

    @Test
    void 포털_오류와_식약처_오류는_502() {
        String gateway = "{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NULL\",\"returnAuthMsg\":\"서비스 접근거부\"}}}";
        assertThatThrownBy(() -> MfdsParser.parse(JSON, gateway)).isInstanceOfSatisfying(MfdsException.class,
                e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getMessage()).contains("서비스 접근거부");
                });
        assertThatThrownBy(() -> MfdsParser.parse(JSON, "{\"header\":{\"resultCode\":\"30\",\"resultMsg\":\"KEY ERROR\"}}"))
                .isInstanceOf(MfdsException.class).hasMessageContaining("30");
        assertThatThrownBy(() -> MfdsParser.parse(JSON, "<html>점검 중</html>")).isInstanceOf(MfdsException.class);
    }

    @Test
    void 한_칸에_든_여러_코드를_모두_푼다() {
        // 줄바꿈·쉼표·공백으로 구분, 9자리(품목기준코드 모양), 앞에 0이 붙은 14자리, 그 밖의 모양(버림)
        var c = MfdsParser.codes("8800000000001\r\n8809900001021\r\n,8809900001031 8800000000001; 202390003\n"
                + "08809900001041 12345 ABC 88099000010");
        assertThat(c.std13()).containsExactly("8800000000001", "8809900001021", "8809900001031", "8809900001041");
        assertThat(c.seq9()).containsExactly("202390003");
        assertThat(MfdsParser.codes(null).std13()).isEmpty();
        assertThat(MfdsParser.codes("  ").seq9()).isEmpty();
    }

    @Test
    void 여러_코드가_든_보고도_첫_표준코드를_저장한다() {
        var p = MfdsParser.parse(JSON, page(1, "[" + item("T1", "8800000000001\\r\\n8809900001021\\r\\n", "처리완료") + "]"));
        assertThat(p.notices().get(0).stdCode()).isEqualTo("8800000000001");
        assertThat(p.notices().get(0).rawJson()).contains("8809900001021");
    }
}

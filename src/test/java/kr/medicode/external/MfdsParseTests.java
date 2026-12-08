package kr.medicode.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** 식약처 API 응답 읽기와 공지 값 뽑기(DB 없이). 응답 모양은 2026-12-07 실제 호출로 확인한 것을 줄여 옮김 */
class MfdsParseTests {

    final JsonMapper json = JsonMapper.builder().build();

    /** 바깥 API HTTP 오류를 할 일로 말한다(12-08 장애 QA: 틀린 키면 "HTTP 403 로 응답했습니다"만 나왔음) */
    @Test
    void httpErrorsSayWhatToDo() {
        assertThat(MfdsClient.httpReason(403)).contains("인증 키", "PUBLIC_API_KEY");
        assertThat(MfdsClient.httpReason(401)).contains("인증 키");
        assertThat(MfdsClient.httpReason(429)).contains("한도");
        assertThat(MfdsClient.httpReason(503)).contains("잠시 뒤");
        assertThat(MfdsClient.httpReason(404)).contains("HTTP 404");
    }

    @Test
    void supplyPageIsFlatList() {
        String body = """
                {"header":{"resultCode":"00","resultMsg":"NORMAL SERVICE."},
                 "body":{"pageNo":1,"totalCount":1361,"numOfRows":2,
                  "items":[{"SUSPEND_REPORT_SEQ":"2015000031","ITEM_SEQ":"201000001"},{"SUSPEND_REPORT_SEQ":"2015000038"}]}}""";
        MfdsClient.Page p = MfdsClient.parse(body, "공급중단", 1, json);
        assertThat(p.total()).isEqualTo(1361);
        assertThat(p.items()).hasSize(2);
        assertThat(p.items().get(0)).containsEntry("ITEM_SEQ", "201000001");
    }

    @Test
    void recallPageWrapsEachItem() {
        String body = """
                {"header":{"resultCode":"00"},"body":{"totalCount":"960",
                 "items":[{"item":{"PRDUCT":"가","STD_CD":"8800648004406,8800648004413"}},{"item":{"PRDUCT":"나"}}]}}""";
        MfdsClient.Page p = MfdsClient.parse(body, "회수·판매중지", 1, json);
        assertThat(p.total()).isEqualTo(960);
        assertThat(p.items()).extracting(m -> m.get("PRDUCT")).containsExactly("가", "나");
    }

    @Test
    void errorsBecomeShortMessages() {
        assertThatThrownBy(() -> MfdsClient.parse("<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg>"
                + "<returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR</returnAuthMsg></cmmMsgHeader></OpenAPI_ServiceResponse>",
                "공급중단", 1, json)).isInstanceOf(MfdsException.class).hasMessageContaining("SERVICE_KEY_IS_NOT_REGISTERED_ERROR");
        assertThatThrownBy(() -> MfdsClient.parse("{\"header\":{\"resultCode\":\"30\",\"resultMsg\":\"키 오류\"}}", "공급중단", 2, json))
                .isInstanceOf(MfdsException.class).hasMessageContaining("30").hasMessageContaining("2쪽");
        assertThatThrownBy(() -> MfdsClient.parse("", "회수·판매중지", 1, json)).isInstanceOf(MfdsException.class);
        assertThatThrownBy(() -> MfdsClient.parse("not json", "회수·판매중지", 1, json)).isInstanceOf(MfdsException.class);
    }

    @Test
    void disabledWithoutKey() {
        MfdsClient c = new MfdsClient("", json);
        assertThat(c.enabled()).isFalse();
        assertThatThrownBy(() -> c.fetch(MfdsNotice.SUPPLY)).isInstanceOf(MfdsException.class).hasMessageContaining("PUBLIC_API_KEY");
    }

    @Test
    void noticeValues() {
        MfdsNotice s = MfdsNotice.of(MfdsNotice.SUPPLY, Map.of("SUSPEND_REPORT_SEQ", " 2015000031 ", "ITEM_SEQ", "201000001",
                "EDI_CODE", "8806495041915, 196000003 \r\n8806495041915,12345", "REPORT_DATE", "20150701", "ITEM_NAME", "가정"));
        assertThat(s.noticeKey()).isEqualTo("2015000031");
        assertThat(s.codes()).containsExactly("8806495041915", "196000003");
        assertThat(s.firstStdCode()).isEqualTo("8806495041915");
        assertThat(s.reportDate()).isEqualTo(LocalDate.of(2015, 7, 1));

        MfdsNotice r = MfdsNotice.of(MfdsNotice.RECALL, Map.of("PRDUCT", "나", "ITEM_SEQ", "20050447", "RTRVL_CMMND_DT", "20261130000000"));
        assertThat(r.noticeKey()).hasSize(40);
        assertThat(r.itemSeq()).isNull();                  // 9자리가 아니면 버림
        assertThat(r.reportDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(MfdsNotice.of(MfdsNotice.RECALL, Map.of("PRDUCT", "나", "ITEM_SEQ", "20050447", "RTRVL_CMMND_DT", "20261130000000"))
                .noticeKey()).isEqualTo(r.noticeKey());
        assertThat(MfdsNotice.of(MfdsNotice.SUPPLY, Map.of("ITEM_NAME", "고유 값 없음"))).isNull();
        assertThat(MfdsNotice.cut("가".repeat(301), 300)).hasSize(300).endsWith("…");
    }

    @Test
    void urgentWithinOneYear() {
        LocalDate today = LocalDate.of(2026, 12, 7);
        MfdsMatcher.Target t = new MfdsMatcher.Target(1L, "A", "990000101", "8809900001011", "202390001", "가정", "가제약");
        MfdsNotice recent = MfdsNotice.of(MfdsNotice.SUPPLY, Map.of("SUSPEND_REPORT_SEQ", "1", "ITEM_SEQ", "202390001",
                "REPORT_DATE", "20251207"));
        MfdsNotice old = MfdsNotice.of(MfdsNotice.SUPPLY, Map.of("SUSPEND_REPORT_SEQ", "2", "ITEM_SEQ", "202390001",
                "REPORT_DATE", "20251206"));
        assertThat(MfdsMatcher.match(List.of(new MfdsMatcher.Stored(1, recent)), List.of(t), today).get(0).priorityFlag())
                .isEqualTo("URGENT");
        var both = MfdsMatcher.match(List.of(new MfdsMatcher.Stored(2, old), new MfdsMatcher.Stored(1, recent)), List.of(t), today);
        assertThat(both).hasSize(1);
        assertThat(both.get(0).causeValue()).isEqualTo("1,2");
        assertThat(both.get(0).mfdsNoticeId()).isEqualTo(1L);
        assertThat(MfdsMatcher.match(List.of(new MfdsMatcher.Stored(2, old)), List.of(t), today).get(0).priorityFlag())
                .isEqualTo("INFO");
    }
}

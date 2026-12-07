package com.medicode.pay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 급여 여부 조회(MDC-026): 심평원 응답(JSON·XML·오류)을 읽는지. */
class PayParseTest {

    @Test
    void JSON_한_건() throws Exception {
        String body = "{\"response\":{\"header\":{\"resultCode\":\"00\",\"resultMsg\":\"NORMAL SERVICE.\"},"
            + "\"body\":{\"items\":{\"item\":{\"mdsCd\":\"076100120\",\"payTpNm\":\"급여\",\"mxCprc\":\"120\",\"adtStaDd\":\"20260101\"}},"
            + "\"totalCount\":1}}}";
        List<PayService.PayRow> rows = PayService.parse(body);
        assertEquals(1, rows.size());
        assertEquals("급여", rows.get(0).payType());
        assertEquals("120", rows.get(0).maxPrice());
    }

    @Test
    void XML_여러_건() throws Exception {
        String body = "<response><header><resultCode>00</resultCode></header><body><items>"
            + "<item><mdsCd>1</mdsCd><payTpNm>급여</payTpNm></item><item><mdsCd>1</mdsCd><payTpNm>삭제</payTpNm></item>"
            + "</items></body></response>";
        assertEquals(2, PayService.parse(body).size());
    }

    @Test
    void 키_미등록은_안내_문장으로() {
        String body = "{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NOT_REGISTERED_ERROR\","
            + "\"returnAuthMsg\":\"등록되지 않은 서비스키\",\"returnReasonCode\":\"30\"}}}";
        Exception e = assertThrows(PayService.ApiError.class, () -> PayService.parse(body));
        assertTrue(e.getMessage().contains("활용 신청"));
    }

    @Test
    void 결과_없음() throws Exception {
        assertEquals(0, PayService.parse("{\"response\":{\"header\":{\"resultCode\":\"00\"},\"body\":{\"items\":\"\",\"totalCount\":0}}}").size());
    }
}

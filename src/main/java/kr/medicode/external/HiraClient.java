package kr.medicode.external;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriUtils;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 심평원 약가기준정보조회서비스(공공데이터포털 15054445) 약가목록조회(MDC-026). 품목 하나를 고를 때만 9자리 보험코드(mdsCd)로 부른다.
 * 응답 읽기(JSON, 오류면 XML)와 항목 이름은 김형준 버전 PayService 를 옮겼다.
 * 키는 식약처와 같은 public-api.service-key(.env 의 PUBLIC_API_KEY)이고, 키와 요청 주소는 로그·메시지에 남기지 않는다.
 * 같은 키로 이 API를 따로 활용 신청해야 하며, 안 했으면 '등록되지 않은 키' 까닭을 돌려준다.
 */
@Component
public class HiraClient {

    static final String URL = "https://apis.data.go.kr/B551182/dgamtCrtrInfoService1.2/getDgamtList";

    /** 약가 목록 한 줄(적용 시작일마다) */
    public record PayRow(String startDate, String payType, String maxPrice, String name, String company, String spec,
                         String unit, String route, String rxType, String changedFrom, String changedTo) {

        /** 화면용 상한금액: 1117646 → "1,117,646". 숫자가 아니면 받은 그대로, 없으면 "-" */
        public String maxPriceText() {
            if (maxPrice == null || maxPrice.isBlank()) {
                return "-";
            }
            try {
                return new DecimalFormat("#,##0.##").format(new BigDecimal(maxPrice.strip()));
            } catch (NumberFormatException e) {
                return maxPrice;
            }
        }

        /** 화면용 적용 시작일: 20260601 → "2026-06-01". 8자리 숫자가 아니면 받은 그대로, 없으면 "-" */
        public String startDateText() {
            if (startDate == null || startDate.isBlank()) {
                return "-";
            }
            String d = startDate.strip();
            return d.matches("\\d{8}") ? d.substring(0, 4) + "-" + d.substring(4, 6) + "-" + d.substring(6) : d;
        }
    }

    /** 응답 JSON은 코드를 숫자로 준다(실측 "chgBfMdsCd": 653102470). 앞자리 0이 빠진 값을 9자리로 되돌린다(MDC-029) */
    static String code9(String v) {
        if (v == null || !v.strip().matches("\\d{1,8}")) {
            return v;
        }
        return "0".repeat(9 - v.strip().length()) + v.strip();
    }

    private final String key;
    private final JsonMapper json;
    private final RestClient http;

    public HiraClient(@Value("${public-api.service-key:}") String serviceKey, JsonMapper json) {
        String k = serviceKey == null ? "" : serviceKey.strip();
        this.key = k.contains("%") ? UriUtils.decode(k, StandardCharsets.UTF_8) : k;
        this.json = json;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(3));
        f.setReadTimeout(Duration.ofSeconds(8));
        this.http = RestClient.builder().requestFactory(f).build();
    }

    public boolean enabled() {
        return !key.isEmpty();
    }

    /** 9자리 보험코드의 약가 목록. 실패하면 까닭만 담은 MfdsException(키·주소 없음) */
    public List<PayRow> lookup(String code) {
        if (!enabled()) {
            throw new MfdsException("공공데이터포털 인증 키(PUBLIC_API_KEY)가 설정되지 않아 조회할 수 없습니다.");
        }
        String[] status = new String[1];
        String body;
        try {
            // 인증 오류도 4xx 본문에 까닭이 오므로 상태와 관계없이 본문을 읽는다
            body = http.get()
                    .uri(URL + "?serviceKey={key}&mdsCd={code}&numOfRows=100&pageNo=1&_type=json", key, code)
                    .exchange((req, res) -> {
                        status[0] = String.valueOf(res.getStatusCode().value());
                        return new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    });
        } catch (ResourceAccessException e) {
            throw new MfdsException("심평원 API에 연결하지 못했습니다(시간 초과·네트워크).");
        } catch (RestClientException e) {
            throw new MfdsException("심평원 API 요청이 실패했습니다.");
        }
        List<PayRow> rows = parse(body, json);
        if (!status[0].startsWith("2")) {
            throw new MfdsException("심평원 API가 " + MfdsClient.httpReason(Integer.parseInt(status[0])));
        }
        return rows;
    }

    /** JSON(_type=json)으로 오지만 오류는 XML로 올 때가 있어 둘 다 읽는다. 적용 시작일 늦은 순 */
    static List<PayRow> parse(String body, JsonMapper json) {
        String b = body == null ? "" : body.strip();
        if (b.isEmpty()) {
            throw new MfdsException("심평원 API가 빈 응답을 주었습니다.");
        }
        List<Map<String, String>> items;
        try {
            items = b.startsWith("<") ? xmlItems(b) : jsonItems(b, json);
        } catch (MfdsException e) {
            throw e;
        } catch (Exception e) {
            throw new MfdsException("심평원 API 응답을 읽지 못했습니다.");
        }
        List<PayRow> out = new ArrayList<>();
        for (Map<String, String> m : items) {
            out.add(new PayRow(m.get("adtStaDd"), m.get("payTpNm"), m.get("mxCprc"), m.get("itmNm"), m.get("mnfEntpNm"),
                    m.get("nomNm"), m.get("unit"), m.get("injcPthNm"), m.get("spcGnlTpNm"), code9(m.get("chgBfMdsCd")),
                    code9(m.get("chgAfMdsCd"))));
        }
        out.sort((x, y) -> String.valueOf(y.startDate()).compareTo(String.valueOf(x.startDate())));
        return out;
    }

    private static List<Map<String, String>> jsonItems(String b, JsonMapper json) {
        JsonNode root = json.readTree(b);
        JsonNode auth = root.path("OpenAPI_ServiceResponse").path("cmmMsgHeader");
        if (!auth.isMissingNode()) {
            throw new MfdsException(authMessage(auth.path("errMsg").asString(""), auth.path("returnAuthMsg").asString("")));
        }
        JsonNode header = root.path("response").path("header");
        if (header.isMissingNode()) {
            header = root.path("header");
        }
        String code = header.path("resultCode").asString("");
        if (!code.isEmpty() && !"00".equals(code)) {
            throw new MfdsException("심평원 API 오류 " + code + " " + header.path("resultMsg").asString(""));
        }
        List<Map<String, String>> out = new ArrayList<>();
        collect(root, out);
        return out;
    }

    private static void collect(JsonNode n, List<Map<String, String>> out) {
        if (n.isObject() && n.has("mdsCd")) {
            Map<String, String> m = new LinkedHashMap<>();
            for (var e : n.properties()) {
                m.put(e.getKey(), e.getValue().isNull() ? null : e.getValue().asString(""));
            }
            out.add(m);
            return;
        }
        if (n.isObject() || n.isArray()) {
            for (JsonNode c : n) {
                collect(c, out);
            }
        }
    }

    private static List<Map<String, String>> xmlItems(String b) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setExpandEntityReferences(false);
        var doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(b.getBytes(StandardCharsets.UTF_8)));
        NodeList err = doc.getElementsByTagName("returnAuthMsg");
        if (err.getLength() > 0) {
            NodeList em = doc.getElementsByTagName("errMsg");
            throw new MfdsException(authMessage(em.getLength() > 0 ? em.item(0).getTextContent() : "", err.item(0).getTextContent()));
        }
        NodeList rc = doc.getElementsByTagName("resultCode");
        if (rc.getLength() > 0 && !"00".equals(rc.item(0).getTextContent().strip())) {
            NodeList rm = doc.getElementsByTagName("resultMsg");
            throw new MfdsException("심평원 API 오류 " + rc.item(0).getTextContent().strip() + " "
                    + (rm.getLength() > 0 ? rm.item(0).getTextContent().strip() : ""));
        }
        List<Map<String, String>> out = new ArrayList<>();
        NodeList items = doc.getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Map<String, String> m = new LinkedHashMap<>();
            for (Node c = items.item(i).getFirstChild(); c != null; c = c.getNextSibling()) {
                if (c instanceof Element e) {
                    m.put(e.getTagName(), e.getTextContent().strip());
                }
            }
            if (m.containsKey("mdsCd")) {
                out.add(m);
            }
        }
        return out;
    }

    private static String authMessage(String err, String auth) {
        String all = err + " " + auth;
        if (all.contains("NOT_REGISTERED")) {
            return "인증 키가 이 API에 등록되지 않았습니다. 공공데이터포털에서 '건강보험심사평가원_약가기준정보조회서비스'를 활용 신청하세요.";
        }
        if (all.contains("LIMITED_NUMBER")) {
            return "오늘 조회 한도를 넘었습니다.";
        }
        return "심평원 API 인증 오류: " + (auth.isBlank() ? err : auth).strip();
    }
}

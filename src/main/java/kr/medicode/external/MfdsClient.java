package kr.medicode.external;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriUtils;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공공데이터포털 식약처 API 두 개(공급중단 보고 15057899, 회수·판매중지 15059114)를 끝까지 받는다(MDC-027 ①).
 * 코드로 찾는 기능이 없어 전체를 쪽(500행)마다 받는다. 응답은 type=json.
 * <ul>
 *   <li>인증 키는 application.yml public-api.service-key(.env 의 PUBLIC_API_KEY). 포털의 Encoding 키(% 가 든 것)를 넣었으면
 *       한 번 풀어서 원래 키로 되돌린 뒤 주소 변수로 넘겨 RestClient 가 한 번만 인코딩하게 한다.</li>
 *   <li>키와 키가 든 요청 주소는 로그·예외 메시지 어디에도 남기지 않는다. 실패는 까닭만 적은 {@link MfdsException} 으로 바꾼다.</li>
 * </ul>
 */
@Component
public class MfdsClient implements MfdsSource {

    static final String SUPPLY_URL = "https://apis.data.go.kr/1471000/MdcinPrdctnIncmeSuplyService2/getMdcinPrdctnIncmeSuplyList";
    static final String RECALL_URL = "https://apis.data.go.kr/1471000/MdcinRtrvlSleStpgeInfoService05/getMdcinRtrvlSleStpgelList05";

    private static final int ROWS = 500;
    private static final int MAX_PAGES = 100;
    private static final List<Pattern> XML_ERR = List.of("returnAuthMsg", "resultMsg", "errMsg").stream()
            .map(tag -> Pattern.compile("<" + tag + ">([^<]{1,100})</" + tag + ">")).toList();
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final String key;
    private final JsonMapper json;
    private final RestClient http;

    public MfdsClient(@Value("${public-api.service-key:}") String serviceKey, JsonMapper json) {
        String k = serviceKey == null ? "" : serviceKey.strip();
        this.key = k.contains("%") ? UriUtils.decode(k, StandardCharsets.UTF_8) : k;
        this.json = json;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(10));
        f.setReadTimeout(Duration.ofSeconds(60));
        this.http = RestClient.builder().requestFactory(f).build();
    }

    /**
     * HTTP 오류를 담당자가 할 일로 바꿔 말한다(12-08 장애 QA: 틀린 키면 "HTTP 403 로 응답했습니다"만 나와 무엇을 할지 몰랐음).
     * 앞에 "OO API가 " 를 붙여 읽는다.
     */
    static String httpReason(int code) {
        if (code == 401 || code == 403) {
            return "인증 키를 받지 않았습니다(HTTP " + code + "). 관리자가 .env 의 PUBLIC_API_KEY 와 공공데이터포털 활용 신청을 확인하세요.";
        }
        if (code == 429) {
            return "호출 한도를 넘었다고 합니다(HTTP 429). 잠시 뒤 다시 하세요.";
        }
        if (code >= 500) {
            return "오류를 냈습니다(HTTP " + code + "). 공공데이터포털 쪽 문제일 수 있으니 잠시 뒤 다시 하세요.";
        }
        return "요청을 받지 않았습니다(HTTP " + code + ").";
    }

    /** 키가 있어야 수집할 수 있다(없으면 식약처 수집만 꺼짐) */
    public boolean enabled() {
        return !key.isEmpty();
    }

    @Override
    public List<Map<String, Object>> fetch(String source) {
        if (!enabled()) {
            throw new MfdsException("공공데이터포털 인증 키(PUBLIC_API_KEY)가 설정되지 않아 수집할 수 없습니다.");
        }
        String url = MfdsNotice.SUPPLY.equals(source) ? SUPPLY_URL : RECALL_URL;
        String label = MfdsNotice.SUPPLY.equals(source) ? "공급중단" : "회수·판매중지";
        List<Map<String, Object>> all = new ArrayList<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            Page p = page(url, label, page);
            all.addAll(p.items());
            if (p.items().isEmpty() || all.size() >= p.total()) {
                return all;
            }
        }
        throw new MfdsException(label + " API: " + MAX_PAGES + "쪽을 넘어 멈췄습니다(받은 " + all.size() + "행).");
    }

    record Page(long total, List<Map<String, Object>> items) {
    }

    private Page page(String url, String label, int page) {
        String body;
        try {
            body = http.get()
                    .uri(url + "?serviceKey={key}&pageNo={page}&numOfRows={rows}&type=json", key, page, ROWS)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new MfdsException(label + " API가 " + httpReason(e.getStatusCode().value()) + " (" + page + "쪽)");
        } catch (ResourceAccessException e) {
            throw new MfdsException(label + " API에 연결하지 못했습니다(시간 초과·네트워크, " + page + "쪽).");
        } catch (RestClientException e) {
            throw new MfdsException(label + " API 요청이 실패했습니다(" + page + "쪽).");
        }
        return parse(body, label, page, json);
    }

    /**
     * 응답 한 쪽을 읽는다. 오류면 공공데이터포털이 JSON 대신 XML(OpenAPI_ServiceResponse)을 주기도 한다.
     * items 는 [{...}] 또는 [{"item":{...}}](회수 API) 또는 {"item":[...]} 모양이 섞여 와서 모두 펼친다.
     */
    @SuppressWarnings("unchecked")
    static Page parse(String body, String label, int page, JsonMapper json) {
        if (body == null || body.isBlank()) {
            throw new MfdsException(label + " API가 빈 응답을 주었습니다(" + page + "쪽).");
        }
        String b = body.strip();
        if (b.startsWith("<")) {
            String why = "JSON이 아닌 응답";
            for (Pattern p : XML_ERR) {
                Matcher m = p.matcher(b);
                if (m.find()) {
                    why = m.group(1).strip();
                    break;
                }
            }
            throw new MfdsException(label + " API 오류: " + why + "(" + page + "쪽).");
        }
        Map<String, Object> root;
        try {
            root = json.readValue(b, MAP);
        } catch (JacksonException e) {
            throw new MfdsException(label + " API 응답을 읽지 못했습니다(JSON 형식 아님, " + page + "쪽).");
        }
        if (root.get("response") instanceof Map<?, ?> r) {
            root = (Map<String, Object>) r;
        }
        Map<String, Object> header = root.get("header") instanceof Map<?, ?> h ? (Map<String, Object>) h : Map.of();
        String code = String.valueOf(header.get("resultCode"));
        if (!"00".equals(code)) {
            throw new MfdsException(label + " API 오류 " + code + ": " + MfdsNotice.cut(String.valueOf(header.get("resultMsg")), 100)
                    + "(" + page + "쪽).");
        }
        Map<String, Object> bodyMap = root.get("body") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        long total = bodyMap.get("totalCount") instanceof Number n ? n.longValue() : parseLong(bodyMap.get("totalCount"));
        Object items = bodyMap.get("items");
        if (items instanceof Map<?, ?> wrap) {
            items = wrap.get("item");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        if (items instanceof Map<?, ?> one) {
            out.add((Map<String, Object>) one);
        } else if (items instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> row) {
                    Map<String, Object> r = (Map<String, Object>) row;
                    if (r.size() == 1 && r.get("item") instanceof Map<?, ?> inner) {
                        r = (Map<String, Object>) inner;
                    }
                    out.add(r);
                }
            }
        }
        return new Page(total, out);
    }

    private static long parseLong(Object o) {
        try {
            return o == null ? 0 : Long.parseLong(o.toString().strip());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

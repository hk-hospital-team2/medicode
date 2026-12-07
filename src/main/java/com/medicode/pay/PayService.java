package com.medicode.pay;

import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels.ItemLink;
import com.medicode.common.Texts;
import com.medicode.mfds.MfdsProperties;
import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.xml.parsers.DocumentBuilderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 급여 여부 조회 (MDC-026, 선택 기능). 심평원 약가기준정보조회서비스(data.go.kr 15054445)의 약가목록조회를
 * 품목 하나를 골랐을 때만 호출한다. 목록 전체를 한 번에 조회하지 않는다.
 * <ul>
 *   <li>조회 코드: 승인으로 바뀐 현재 연결 → 공고의 "표준코드" 열 → 점검 결과의 현재 코드 중 9자리 보험코드</li>
 *   <li>성공한 결과는 정해진 시간(기본 10분) 동안 다시 쓴다</li>
 *   <li>실패하면 '확인할 수 없음'과 사유만 보여 주고 값을 채우지 않는다</li>
 * </ul>
 */
@Service
public class PayService {

    private static final Logger log = LoggerFactory.getLogger(PayService.class);

    private final BidMapper bids;
    private final CheckMapper checks;
    private final MfdsProperties mfds;
    private final String serviceKey;
    private final String url;
    private final Duration ttl;
    private final RestClient http;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Map<String, PayResult> cache = new ConcurrentHashMap<>();

    public PayService(BidMapper bids, CheckMapper checks, MfdsProperties mfds,
                      @Value("${medicode.hira.service-key:}") String serviceKey,
                      @Value("${medicode.hira.url:https://apis.data.go.kr/B551182/dgamtCrtrInfoService1.2/getDgamtList}") String url,
                      @Value("${medicode.hira.cache-minutes:10}") long cacheMinutes) {
        this.bids = bids;
        this.checks = checks;
        this.mfds = mfds;
        this.serviceKey = serviceKey;
        this.url = url;
        this.ttl = Duration.ofMinutes(cacheMinutes);
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(3));
        f.setReadTimeout(Duration.ofSeconds(8));
        this.http = RestClient.builder().requestFactory(f).build();
    }

    /** 약가 목록 한 줄 (적용시작일자별). */
    public record PayRow(String startDate, String payType, String maxPrice, String name, String company, String spec,
                         String unit, String route, String rxType, String changedFrom, String changedTo) implements Serializable {
    }

    /** 조회 결과. ok=false이면 화면에 '확인할 수 없음'과 message만 보여 준다. */
    public record PayResult(String hospCode, String code, boolean ok, String message, List<PayRow> rows,
                            LocalDateTime checkedAt, boolean cached) implements Serializable {
        public PayRow latest() {
            return rows == null || rows.isEmpty() ? null : rows.get(0);
        }

        PayResult reused(String hosp) {
            return new PayResult(hosp, code, ok, message, rows, checkedAt, true);
        }
    }

    public PayResult lookup(String hospCode) {
        HospItem item = bids.item(hospCode);
        if (item == null) {
            return fail(hospCode, null, "원내코드를 찾을 수 없습니다.");
        }
        String code = codeOf(item);
        if (code == null) {
            return fail(hospCode, null, "9자리 보험코드가 없는 품목이라 조회할 수 없습니다 (비급여·원료 약품 등).");
        }
        PayResult hit = cache.get(code);
        if (hit != null && hit.checkedAt.plus(ttl).isAfter(LocalDateTime.now())) {
            return hit.reused(hospCode);
        }
        String key = key();
        if (key == null) {
            return fail(hospCode, code, "공공데이터포털 API 키가 없습니다 (application-local.yml의 medicode.hira.service-key).");
        }
        try {
            String u = url + (url.contains("?") ? "&" : "?") + "serviceKey=" + URLEncoder.encode(key, StandardCharsets.UTF_8)
                + "&mdsCd=" + code + "&numOfRows=100&pageNo=1&_type=json";
            // 인증 오류도 4xx 본문에 사유가 오므로 상태와 관계없이 본문을 읽는다
            String[] status = new String[1];
            String body = http.get().uri(URI.create(u)).exchange((req, res) -> {
                status[0] = String.valueOf(res.getStatusCode().value());
                return new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
            });
            List<PayRow> rows;
            try {
                rows = parse(body);
            } catch (ApiError e) {
                throw e;
            } catch (Exception e) {
                throw new ApiError("심평원 API 응답을 읽지 못했습니다 (HTTP " + status[0] + ").");
            }
            if (!status[0].startsWith("2")) {
                throw new ApiError("심평원 API 응답 오류 (HTTP " + status[0] + ").");
            }
            rows.sort(Comparator.comparing((PayRow r) -> r.startDate == null ? "" : r.startDate).reversed());
            PayResult r = new PayResult(hospCode, code, true,
                rows.isEmpty() ? "심평원 약가 목록에서 이 코드를 찾지 못했습니다 (급여 목록에 없거나 삭제된 코드일 수 있음)." : "",
                rows, LocalDateTime.now(), false);
            cache.put(code, r);
            return r;
        } catch (ApiError e) {
            return fail(hospCode, code, e.getMessage());
        } catch (Exception e) {
            log.warn("급여 여부 조회 실패 {}", code, e);
            return fail(hospCode, code, "심평원 API 응답을 받지 못했습니다 (" + e.getClass().getSimpleName() + ").");
        }
    }

    /** 조회할 9자리 보험코드. */
    String codeOf(HospItem item) {
        var o = checks.override(item.hospCode);
        if (o != null && Texts.isCode9(o.toCode)) {
            return o.toCode;
        }
        String col = Texts.clean(item.stdCol);
        if (Texts.isCode9(col)) {
            return col;
        }
        ItemLink l = checks.link(item.hospCode);
        String cur = l == null ? null : Texts.clean(l.curCode);
        return Texts.isCode9(cur) ? cur : null;
    }

    private String key() {
        String k = serviceKey != null && !serviceKey.isBlank() ? serviceKey : (mfds.hasKey() ? mfds.getServiceKey() : null);
        return k == null || k.isBlank() || k.startsWith("YOUR_") ? null : k;
    }

    private static PayResult fail(String hosp, String code, String why) {
        return new PayResult(hosp, code, false, why, List.of(), LocalDateTime.now(), false);
    }

    static class ApiError extends RuntimeException {
        ApiError(String m) {
            super(m);
        }
    }

    /** JSON(_type=json)으로 오지만 오류는 XML로 올 때가 있어 둘 다 읽는다. */
    static List<PayRow> parse(String body) throws Exception {
        String b = body == null ? "" : body.trim();
        List<Map<String, String>> items = b.startsWith("<") ? xmlItems(b) : jsonItems(b);
        List<PayRow> out = new ArrayList<>();
        for (Map<String, String> m : items) {
            out.add(new PayRow(m.get("adtStaDd"), m.get("payTpNm"), m.get("mxCprc"), m.get("itmNm"), m.get("mnfEntpNm"),
                m.get("nomNm"), m.get("unit"), m.get("injcPthNm"), m.get("spcGnlTpNm"), m.get("chgBfMdsCd"), m.get("chgAfMdsCd")));
        }
        return out;
    }

    private static List<Map<String, String>> jsonItems(String b) {
        JsonNode root = JSON.readTree(b.isEmpty() ? "{}" : b);
        JsonNode auth = root.path("OpenAPI_ServiceResponse").path("cmmMsgHeader");
        if (!auth.isMissingNode()) {
            throw new ApiError(authMessage(auth.path("errMsg").asString(""), auth.path("returnAuthMsg").asString("")));
        }
        JsonNode header = root.path("response").path("header");
        if (header.isMissingNode()) {
            header = root.path("header");
        }
        String code = header.path("resultCode").asString("");
        if (!code.isEmpty() && !"00".equals(code)) {
            throw new ApiError("심평원 API 오류 " + code + " " + header.path("resultMsg").asString(""));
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
            throw new ApiError(authMessage(em.getLength() > 0 ? em.item(0).getTextContent() : "", err.item(0).getTextContent()));
        }
        NodeList rc = doc.getElementsByTagName("resultCode");
        if (rc.getLength() > 0 && !"00".equals(rc.item(0).getTextContent().trim())) {
            NodeList rm = doc.getElementsByTagName("resultMsg");
            throw new ApiError("심평원 API 오류 " + rc.item(0).getTextContent().trim() + " " + (rm.getLength() > 0 ? rm.item(0).getTextContent() : ""));
        }
        List<Map<String, String>> out = new ArrayList<>();
        NodeList items = doc.getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Map<String, String> m = new LinkedHashMap<>();
            for (Node c = items.item(i).getFirstChild(); c != null; c = c.getNextSibling()) {
                if (c instanceof Element e) {
                    m.put(e.getTagName(), e.getTextContent().trim());
                }
            }
            if (m.containsKey("mdsCd")) {
                out.add(m);
            }
        }
        return out;
    }

    private static String authMessage(String err, String auth) {
        if (err.contains("NOT_REGISTERED")) {
            return "서비스 키가 이 API에 등록되지 않았습니다. 공공데이터포털에서 '건강보험심사평가원_약가기준정보조회서비스'를 활용 신청하세요.";
        }
        if (err.contains("LIMITED_NUMBER")) {
            return "오늘 조회 한도(개발계정 10,000건)를 넘었습니다.";
        }
        return "심평원 API 인증 오류: " + (auth.isBlank() ? err : auth);
    }
}

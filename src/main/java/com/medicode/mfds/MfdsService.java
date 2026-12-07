package com.medicode.mfds;

import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels.ItemLink;
import com.medicode.common.Texts;
import com.medicode.mfds.MfdsMapper.Match;
import com.medicode.mfds.MfdsMapper.MfdsNotice;
import com.medicode.stdcode.StdMapper;
import com.medicode.stdcode.StdModels.StdRow;
import com.medicode.stdcode.StdModels.StdVersion;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 식약처 공급중단·회수(판매중지) 정보 수집과 원내 품목 대조 (MDC-027, v1.1.0 보완).
 * <ul>
 *   <li>공급중단 API(15057899): 코드로 검색할 수 없어 전체를 받아 ① 품목기준코드 ② 표준코드 ③ 제품명+업체명 순서로 대조</li>
 *   <li>회수 API(15059114): ① 표준코드 ② 품목기준코드 순서로 대조</li>
 * </ul>
 * 같은 공고는 한 번만 저장한다. API 키가 없으면 건너뛰고 실행 기록에 남긴다.
 * 실행은 Spring Batch 작업(mfdsJob)으로 매일 정해진 시각 또는 관리자 [지금 수집] 버튼으로 한다.
 */
@Service
public class MfdsService {

    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 300;

    private final MfdsProperties props;
    private final MfdsMapper mapper;
    private final BidMapper bids;
    private final CheckMapper checks;
    private final StdMapper std;
    private final AuditService audit;
    private final RestClient http = RestClient.create();
    private final JsonMapper json = JsonMapper.builder().build();

    public MfdsService(MfdsProperties props, MfdsMapper mapper, BidMapper bids, CheckMapper checks, StdMapper std, AuditService audit) {
        this.props = props;
        this.mapper = mapper;
        this.bids = bids;
        this.checks = checks;
        this.std = std;
        this.audit = audit;
    }

    public record Result(boolean skipped, String message) {
    }

    public Result collectAndMatch(AppUser user) {
        if (!props.hasKey()) {
            return new Result(true, "건너뜀: API 키가 없습니다 (application-local.yml의 medicode.mfds.service-key)");
        }
        List<String> notes = new ArrayList<>();
        for (MfdsProperties.Endpoint ep : props.getEndpoints()) {
            if (ep.getUrl() == null || ep.getUrl().isBlank()) {
                notes.add(ep.getKind() + " 요청 주소 미설정");
                continue;
            }
            notes.add(ep.getKind() + " 신규 " + collectEndpoint(ep) + "건");
        }
        int matched = match();
        String msg = String.join(" · ", notes) + " · 원내 품목 대조 " + matched + "건";
        audit.log(user, "식약처 수집", "공급중단·회수", msg);
        return new Result(false, msg);
    }

    private int collectEndpoint(MfdsProperties.Endpoint ep) {
        int added = 0;
        for (int page = 1; page <= MAX_PAGES; page++) {
            String url = ep.getUrl() + (ep.getUrl().contains("?") ? "&" : "?")
                + "serviceKey=" + URLEncoder.encode(props.getServiceKey(), StandardCharsets.UTF_8)
                + "&type=json&pageNo=" + page + "&numOfRows=" + PAGE_SIZE;
            String body = http.get().uri(URI.create(url)).retrieve().body(String.class);
            JsonNode root = json.readTree(body == null ? "{}" : body);
            String code = root.path("header").path("resultCode").asString(root.path("response").path("header").path("resultCode").asString(""));
            if (!code.isEmpty() && !"00".equals(code)) {
                throw new IllegalStateException(ep.getKind() + " API 오류 " + code + " "
                    + root.path("header").path("resultMsg").asString(root.path("response").path("header").path("resultMsg").asString("")));
            }
            List<JsonNode> list = items(root, ep.getListPath());
            for (JsonNode it : list) {
                MfdsNotice n = new MfdsNotice();
                n.kind = ep.getKind();
                n.itemSeq = Texts.cut(field(it, ep, "item-seq"), 100);
                n.stdCode = field(it, ep, "std-code");   // 회수 API는 표준코드가 쉼표로 여러 개
                n.itemName = Texts.cut(field(it, ep, "item-name"), 500);
                n.company = Texts.cut(field(it, ep, "company"), 200);
                n.reason = Texts.cut(field(it, ep, "reason"), 1000);
                n.noticeDate = Texts.cut(field(it, ep, "date"), 20);
                String key = field(it, ep, "key");
                n.noticeKey = n.kind + "|" + (key.isEmpty()
                    ? hash(n.itemSeq + "|" + n.stdCode + "|" + n.noticeDate + "|" + n.reason) : key);
                if (mapper.findIdByKey(n.noticeKey) == null) {
                    mapper.insert(n);
                    added++;
                }
            }
            if (list.size() < PAGE_SIZE) {
                break;
            }
        }
        return added;
    }

    /** 원내 품목과 대조한다. 종류(공급중단·회수)마다 설정한 순서로 처음 맞는 방법을 쓴다. */
    public int match() {
        Map<String, List<String>> byItemCode = new HashMap<>();
        Map<String, List<String>> byRep = new HashMap<>();
        Map<String, List<String>> byName = new HashMap<>();
        for (HospItem h : bids.items()) {
            ItemLink l = checks.link(h.hospCode);
            if (l == null || l.repCode == null) {
                continue;
            }
            if (l.itemCode != null) {
                byItemCode.computeIfAbsent(l.itemCode, k -> new ArrayList<>()).add(h.hospCode);
            }
            byRep.computeIfAbsent(l.repCode, k -> new ArrayList<>()).add(h.hospCode);
            if (l.productName != null && l.company != null) {
                byName.computeIfAbsent(nameKey(l.productName, l.company), k -> new ArrayList<>()).add(h.hospCode);
            }
        }
        // 공지의 표준코드(13자리, 포장 단위) → 같은 제품의 대표코드
        StdVersion v = std.current();
        List<MfdsNotice> notices = mapper.all();
        Map<String, String> repOfStd = new HashMap<>();
        if (v != null) {
            List<String> stds = notices.stream().flatMap(n -> stdCodes(n.stdCode).stream()).distinct().toList();
            for (int i = 0; i < stds.size(); i += 1000) {
                for (StdRow r : std.findByStdCodes(v.versionId, stds.subList(i, Math.min(stds.size(), i + 1000)))) {
                    repOfStd.put(r.stdCode, r.repCode);
                }
            }
        }
        Map<String, String> orderOf = new HashMap<>();
        props.getEndpoints().forEach(ep -> orderOf.put(ep.getKind(), ep.getMatchOrder()));
        mapper.clearMatches();
        int n = 0;
        for (MfdsNotice notice : notices) {
            List<String> codes = null;
            String by = null;
            for (String way : orderOf.getOrDefault(notice.kind, "item-seq,std-code,name").split(",")) {
                switch (way.trim()) {
                    case "item-seq" -> {
                        String k = Texts.clean(notice.itemSeq);
                        if (!k.isEmpty() && byItemCode.containsKey(k)) {
                            codes = byItemCode.get(k);
                            by = "품목기준코드";
                        }
                    }
                    case "std-code" -> {
                        List<String> hit = new ArrayList<>();
                        for (String sc : stdCodes(notice.stdCode)) {
                            String rep = repOfStd.get(sc);
                            if (rep != null && byRep.containsKey(rep)) {
                                byRep.get(rep).stream().filter(c -> !hit.contains(c)).forEach(hit::add);
                            }
                        }
                        if (!hit.isEmpty()) {
                            codes = hit;
                            by = "표준코드";
                        }
                    }
                    case "name" -> {
                        if (notice.itemName != null && notice.company != null) {
                            String k = nameKey(notice.itemName, notice.company);
                            if (byName.containsKey(k)) {
                                codes = byName.get(k);
                                by = "제품명·업체명";
                            }
                        }
                    }
                    default -> {
                    }
                }
                if (codes != null) {
                    break;
                }
            }
            if (codes == null) {
                continue;
            }
            for (String code : codes) {
                Match m = new Match();
                m.noticeId = notice.id;
                m.hospCode = code;
                m.matchBy = by;
                mapper.insertMatch(m);
                n++;
            }
        }
        return n;
    }

    /** "8800648004406,8800648004413"처럼 이어 붙은 칸에서 13자리 표준코드만 뽑는다. */
    static List<String> stdCodes(String s) {
        List<String> out = new ArrayList<>();
        if (s != null) {
            for (String p : s.split("[,\\s/;]+")) {
                if (p.matches("\\d{13}")) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    static String nameKey(String name, String company) {
        return Texts.key(name).replaceAll("[()\\[\\]]", "") + "|" + Texts.companyKey(company);
    }

    private static List<JsonNode> items(JsonNode root, String path) {
        JsonNode node = root;
        for (String p : path.split("\\.")) {
            node = node.path(p);
        }
        if (node.isMissingNode()) {   // 응답이 response.body.items 형태인 경우
            node = root.path("response");
            for (String p : path.split("\\.")) {
                node = node.path(p);
            }
        }
        if (!node.isArray() && node.has("item")) {
            node = node.path("item");
        }
        List<JsonNode> out = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(x -> out.add(x.has("item") ? x.path("item") : x));
        } else if (node.isObject()) {
            out.add(node);
        }
        return out;
    }

    private static String field(JsonNode it, MfdsProperties.Endpoint ep, String name) {
        String k = ep.getFields().get(name);
        if (k == null || k.isBlank()) {
            return "";
        }
        JsonNode v = it.path(k);
        return v.isMissingNode() || v.isNull() ? "" : Texts.clean(v.asString());
    }

    private static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))).substring(0, 40);
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }

    public List<MfdsNotice> recent(int limit) {
        return mapper.recent(limit);
    }

    public int count() {
        return mapper.count();
    }

    public List<Match> matchesOf(String code) {
        return mapper.matchesOf(code);
    }

    public MfdsProperties props() {
        return props;
    }
}

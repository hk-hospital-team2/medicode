package kr.medicode.external;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;

import kr.medicode.external.MfdsRecords.Codes;
import kr.medicode.external.MfdsRecords.Notice;
import kr.medicode.external.MfdsRecords.Page;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공급중단 API(15057899) JSON 응답 읽기. 필드 이름은 포털 문서의 출력결과 표(SUSPEND_REPORT_SEQ, EDI_CODE, ITEM_SEQ …)를 따른다.
 * 실제 응답을 한 번 받아 확인했다(2026-12-07): items 는 배열, 표준코드 칸에는 코드가 여러 개 들어 있다. 다른 모양(item 으로 한 번 더 싸는 경우)도 받아 준다.
 */
final class MfdsParser {

    /** 진행단계(REPORT_PGS_CODE) 가운데 공급중단으로 보지 않는 것 */
    private static final Set<String> WITHDRAWN = Set.of("취하", "삭제");
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;

    private MfdsParser() {
    }

    static Page parse(JsonMapper json, String raw) {
        JsonNode root;
        try {
            root = json.readTree(raw);
        } catch (RuntimeException e) {
            throw new MfdsException(HttpStatus.BAD_GATEWAY, "식약처 응답을 JSON으로 읽을 수 없습니다(인증키 오류일 수 있음).");
        }
        JsonNode gateway = root.path("OpenAPI_ServiceResponse").path("cmmMsgHeader");
        if (!gateway.isMissingNode()) {
            throw new MfdsException(HttpStatus.BAD_GATEWAY, "공공데이터포털 오류: " + text(gateway, "returnAuthMsg")
                    + " (" + text(gateway, "errMsg") + ")");
        }
        JsonNode top = root.has("response") ? root.get("response") : root;
        String code = text(top.path("header"), "resultCode");
        if (code != null && !"00".equals(code)) {
            throw new MfdsException(HttpStatus.BAD_GATEWAY, "식약처 오류 응답: " + text(top.path("header"), "resultMsg")
                    + " (" + code + ")");
        }
        JsonNode body = top.path("body");
        int total = body.path("totalCount").asInt(0);
        List<Notice> notices = new ArrayList<>();
        int skipped = 0;
        for (JsonNode item : items(body.path("items"))) {
            String key = text(item, "SUSPEND_REPORT_SEQ");
            if (key == null || key.length() > 50 || WITHDRAWN.contains(String.valueOf(text(item, "REPORT_PGS_CODE")))) {
                skipped++;
                continue;
            }
            Codes codes = codes(text(item, "EDI_CODE"));
            String std = codes.std13().isEmpty() ? null : codes.std13().get(0);
            String seq = text(item, "ITEM_SEQ");
            notices.add(new Notice(key,
                    seq != null && seq.length() <= 9 ? seq : null,
                    std,
                    cut(text(item, "ITEM_NAME"), 300), cut(text(item, "ENTP_NAME"), 100),
                    cut(text(item, "SUSPEND_REASON"), 500), date(text(item, "REPORT_DATE")), item.toString()));
        }
        return new Page(total, notices, skipped);
    }

    /** items 가 배열이거나, {"item": …} 로 한 번 더 싸여 있거나, 하나뿐이어도 읽는다 */
    private static List<JsonNode> items(JsonNode items) {
        List<JsonNode> out = new ArrayList<>();
        if (items.isMissingNode() || items.isNull() || (items.isString() && items.asString().isBlank())) {
            return out;
        }
        JsonNode list = items.has("item") ? items.get("item") : items;
        if (list.isArray()) {
            for (JsonNode n : list) {
                out.add(n.has("item") ? n.get("item") : n);
            }
        } else if (list.isObject()) {
            out.add(list);
        }
        return out;
    }

    /**
     * 표준코드 칸(EDI_CODE) 하나에서 코드를 모두 풀어낸다. 실제 응답에는 한 칸에 코드가 줄바꿈·쉼표로 여러 개 들어 있고(최대 50개)
     * 9자리 값(품목기준코드 모양)만 있거나 앞에 0이 붙은 14자리도 있다. 그 밖의 모양은 버린다.
     */
    static Codes codes(String edi) {
        Set<String> std = new java.util.LinkedHashSet<>();
        Set<String> seq = new java.util.LinkedHashSet<>();
        if (edi != null) {
            for (String t : edi.split("[\\s,;]+")) {
                if (t.matches("\\d{13}")) {
                    std.add(t);
                } else if (t.matches("0\\d{13}")) {
                    std.add(t.substring(1));
                } else if (t.matches("\\d{9}")) {
                    seq.add(t);
                }
            }
        }
        return new Codes(List.copyOf(std), List.copyOf(seq));
    }

    static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = v.asString().trim();
        return s.isEmpty() ? null : s;
    }

    static LocalDate date(String yyyymmdd) {
        if (yyyymmdd == null) {
            return null;
        }
        try {
            return LocalDate.parse(yyyymmdd, YMD);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}

package kr.medicode.external;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 식약처 공지 한 건(MDC-027). 받은 원문(raw)에서 저장·대조에 쓸 값을 뽑는다. 원문은 그대로 둔다.
 * <ul>
 *   <li>SUPPLY 공급중단 보고: 고유 값 SUSPEND_REPORT_SEQ, 품목기준코드 ITEM_SEQ, 코드 EDI_CODE(13자리 표준코드·9자리 보험코드가
 *       쉼표로 여럿), 제품 ITEM_NAME, 업체 ENTP_NAME, 사유 SUSPEND_REASON, 일자 REPORT_DATE(보고일)</li>
 *   <li>RECALL 회수·판매중지: 고유 값이 없어 아래 값들을 이은 SHA-1, 품목기준코드 ITEM_SEQ, 코드 STD_CD(13자리 여럿), 제품 PRDUCT,
 *       업체 ENTRPS, 사유 RTRVL_RESN, 일자 RECALL_COMMAND_DATE(회수 명령일)</li>
 * </ul>
 * 코드는 숫자만 남겨 9자리·13자리만 쓴다(원문에 공백·줄바꿈이 섞여 온다).
 */
public record MfdsNotice(String source, String noticeKey, String itemSeq, List<String> codes, String productName,
                         String company, String reason, LocalDate reportDate, Map<String, Object> raw) {

    public static final String SUPPLY = "SUPPLY";
    public static final String RECALL = "RECALL";

    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;

    public MfdsNotice {
        codes = List.copyOf(codes);
    }

    /** 원문 한 행을 읽는다. 고유 값을 만들 수 없으면 null(저장하지 않음) */
    public static MfdsNotice of(String source, Map<String, Object> raw) {
        return switch (source) {
            case SUPPLY -> supply(raw);
            case RECALL -> recall(raw);
            default -> throw new IllegalArgumentException("모르는 공지 종류: " + source);
        };
    }

    static MfdsNotice supply(Map<String, Object> raw) {
        String key = digits(text(raw, "SUSPEND_REPORT_SEQ"));
        if (key == null || key.length() > 50) {
            return null;
        }
        return new MfdsNotice(SUPPLY, key, seq(text(raw, "ITEM_SEQ")), codes(text(raw, "EDI_CODE")),
                cut(text(raw, "ITEM_NAME"), 300), cut(text(raw, "ENTP_NAME"), 100), cut(text(raw, "SUSPEND_REASON"), 500),
                date(text(raw, "REPORT_DATE")), raw);
    }

    static MfdsNotice recall(Map<String, Object> raw) {
        String product = text(raw, "PRDUCT");
        String seq = seq(text(raw, "ITEM_SEQ"));
        String std = text(raw, "STD_CD");
        String company = text(raw, "ENTRPS");
        String reason = text(raw, "RTRVL_RESN");
        String day = text(raw, "RECALL_COMMAND_DATE");
        if (day == null) {
            day = text(raw, "RTRVL_CMMND_DT");
        }
        if (product == null && seq == null && std == null) {
            return null;
        }
        String key = sha1(String.join("|", Objects.toString(seq, ""), Objects.toString(std, ""),
                Objects.toString(product, ""), Objects.toString(company, ""), Objects.toString(day, ""),
                Objects.toString(reason, "")));
        return new MfdsNotice(RECALL, key, seq, codes(std), cut(product, 300), cut(company, 100), cut(reason, 500),
                date(day), raw);
    }

    /** 13자리 표준코드 가운데 첫째(mfds_notice.std_code 열). 없으면 null */
    public String firstStdCode() {
        return codes.stream().filter(c -> c.length() == 13).findFirst().orElse(null);
    }

    public String kindLabel() {
        return SUPPLY.equals(source) ? "공급중단" : "회수·판매중지";
    }

    static String text(Map<String, Object> raw, String field) {
        Object v = raw.get(field);
        if (v == null) {
            return null;
        }
        String s = v.toString().strip();
        return s.isEmpty() ? null : s;
    }

    static String digits(String s) {
        if (s == null) {
            return null;
        }
        String d = s.replaceAll("\\D", "");
        return d.isEmpty() ? null : d;
    }

    static String seq(String s) {
        String d = digits(s);
        return d != null && d.length() == 9 ? d : null;
    }

    /** "8806..., 8806...\r\n" 처럼 여럿이 섞인 칸에서 9자리·13자리 숫자만 순서대로(중복 없이) */
    static List<String> codes(String s) {
        if (s == null) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String part : s.split("[^0-9]+")) {
            if (part.length() == 9 || part.length() == 13) {
                out.add(part);
            }
        }
        return new ArrayList<>(out);
    }

    /** yyyyMMdd(뒤에 시각이 붙어도 앞 8자리). 못 읽으면 null */
    static LocalDate date(String s) {
        String d = digits(s);
        if (d == null || d.length() < 8) {
            return null;
        }
        try {
            return LocalDate.parse(d.substring(0, 8), YMD);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    static String cut(String s, int max) {
        if (s == null || s.codePointCount(0, s.length()) <= max) {
            return s;
        }
        return s.substring(0, s.offsetByCodePoints(0, max - 1)) + "…";
    }

    static String sha1(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

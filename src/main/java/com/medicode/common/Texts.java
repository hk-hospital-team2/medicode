package com.medicode.common;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 문자열·코드 정리 도구. 코드는 항상 문자열로 다뤄 앞자리 0을 보존한다. */
public final class Texts {

    private static final Pattern CODE9 = Pattern.compile("\\d{9}");
    private static final Pattern NUM = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern DATE = Pattern.compile("(\\d{4})[-.]?(\\d{2})[-.]?(\\d{2})");

    /** 근거·의견 칸의 최대 글자 수 (DB VARCHAR(1000)). 넘으면 자르지 않고 거절한다. */
    public static final int MAX_TEXT = 1000;

    private Texts() {
    }

    /** null → "", 줄바꿈·연속 공백·&nbsp;를 공백 하나로 정리한다. */
    public static String clean(String s) {
        if (s == null) {
            return "";
        }
        return s.replace(' ', ' ').replaceAll("\\s+", " ").trim();
    }

    /** 헤더 비교용: 모든 공백을 없앤다. */
    public static String key(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "").replace(" ", "");
    }

    /**
     * 업체명 비교용 정리 (MDC-010, 팀 이슈 I-19 대조 규칙 = 정답표 일치 137 · 다름 12 · 비교 불가 14):
     * (주)·㈜·주식회사·(유)·㈲·유한회사·공백·마침표·쉼표·붙임표(-)를 지우고 영문은 소문자로. 다른 괄호는 지우지 않는다.
     * 예) "한국쿄와기린(주)" → "한국쿄와기린", "(주)사노피-아벤티스코리아" → "사노피아벤티스코리아"
     */
    public static String companyKey(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("(주)", "").replace("㈜", "").replace("주식회사", "").replace("(유)", "").replace("㈲", "")
            .replace("유한회사", "").replaceAll("[\\s.,\\-\\u00a0]", "").toLowerCase(java.util.Locale.ROOT);
    }

    /** 같은 업체인가 (I-19): 정리한 두 이름 중 한쪽이 다른 쪽을 포함하면 같다. 어느 한쪽이라도 비면 false. */
    public static boolean sameCompany(String a, String b) {
        String x = companyKey(a);
        String y = companyKey(b);
        return !x.isEmpty() && !y.isEmpty() && (x.contains(y) || y.contains(x));
    }

    /** 근거·의견 길이 확인: MAX_TEXT자를 넘으면 BusinessException. */
    public static void requireMaxLength(String s, String label) {
        int n = s == null ? 0 : s.trim().length();
        if (n > MAX_TEXT) {
            throw new BusinessException(String.format("%s %,d자까지 입력할 수 있습니다 (지금 %,d자).", label, MAX_TEXT, n));
        }
    }

    /** LIKE 검색어의 %, _, \ 를 글자 그대로 찾도록 바꾼다 (MariaDB 기본 이스케이프 문자 \). */
    public static String likeEscape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * 심평원 CSV 날짜 칸을 yyyy-MM-dd로 맞춘다. yyyyMMdd · yyyy-MM-dd · yyyy.MM.dd를 읽고,
     * 원본에 있는 없는 날짜(예: 11월 31일)는 그 달 마지막 날로 바꾼다.
     * 9999로 시작하는 '종료 없음' 값과 읽을 수 없는 값은 그대로 둔다.
     */
    public static String normDate(String s) {
        String v = clean(s);
        if (v.isEmpty()) {
            return null;
        }
        Matcher m = DATE.matcher(v);
        if (!m.matches() || v.startsWith("9999")) {
            return cut(v, 10);
        }
        int month = Integer.parseInt(m.group(2));
        int day = Integer.parseInt(m.group(3));
        if (month < 1 || month > 12 || day < 1) {
            return cut(v, 10);
        }
        java.time.YearMonth ym = java.time.YearMonth.of(Integer.parseInt(m.group(1)), month);
        return ym.atDay(Math.min(day, ym.lengthOfMonth())).toString();
    }

    public static boolean isCode9(String s) {
        return s != null && CODE9.matcher(s).matches();
    }

    /** 문자열에 들어 있는 숫자(소수 포함)를 모은다. 쉼표는 지운다. */
    public static Set<String> nums(String s) {
        Set<String> out = new LinkedHashSet<>();
        if (s == null) {
            return out;
        }
        Matcher m = NUM.matcher(s.replace(",", ""));
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }

    /** 양도양수 종료일 등 날짜 칸이 실제 날짜인지 (빈 값·9999로 시작하면 아님). */
    public static boolean finite(String date) {
        return date != null && !date.isBlank() && !date.startsWith("9999");
    }

    public static String cut(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    public static String nz(String s) {
        return s == null ? "" : s;
    }

    public static String left(String s, int n) {
        if (s == null) {
            return "";
        }
        return s.length() <= n ? s : s.substring(0, n);
    }
}

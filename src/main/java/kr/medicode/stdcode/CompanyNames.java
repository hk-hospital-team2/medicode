package kr.medicode.stdcode;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 업체명 비교용 정리(MDC-010, 이슈 I-19). 팀 대조 스크립트 규칙:
 * (주)·㈜·주식회사·(유)·㈲·유한회사·띄어쓰기·마침표·쉼표·붙임표(-)를 지우고 영문은 소문자로. 다른 괄호는 지우지 않는다.
 * 정리한 두 값 중 한쪽이 다른 쪽을 포함하면 같은 업체로 본다({@link #same}).
 */
public final class CompanyNames {

    private static final Pattern NOISE = Pattern.compile("\\(주\\)|㈜|주식회사|\\(유\\)|㈲|유한회사|[\\s.,\\-]");

    private CompanyNames() {
    }

    public static String normalize(String name) {
        if (name == null) {
            return null;
        }
        String n = NOISE.matcher(name).replaceAll("").toLowerCase(Locale.ROOT);
        return n.isEmpty() ? null : n;
    }

    /** 정리한 업체명 둘이 같은 업체인가: 한쪽이 다른 쪽을 포함하면 같음. 어느 한쪽이라도 비면 false */
    public static boolean same(String a, String b) {
        String x = normalize(a);
        String y = normalize(b);
        return x != null && y != null && (x.contains(y) || y.contains(x));
    }
}

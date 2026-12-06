package kr.medicode.stdcode;

import java.util.regex.Pattern;

/** 업체명 비교용 정리(MDC-010): (주)·㈜·주식회사·(유)·㈲·유한회사·공백·마침표를 지운다. */
public final class CompanyNames {

    private static final Pattern NOISE = Pattern.compile("\\(주\\)|㈜|주식회사|\\(유\\)|㈲|유한회사|[\\s.]");

    private CompanyNames() {
    }

    public static String normalize(String name) {
        if (name == null) {
            return null;
        }
        String n = NOISE.matcher(name).replaceAll("");
        return n.isEmpty() ? null : n;
    }
}

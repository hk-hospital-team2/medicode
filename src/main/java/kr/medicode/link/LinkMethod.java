package kr.medicode.link;

import java.util.List;

/**
 * 연결 방식(item_link.link_method, MDC-010). 화면에 왜 연결됐는지 보이게 이름을 붙인다.
 * 자동 연결은 ① → ②-1 → ②-2 → ③ 순서로 처음 맞는 것을 쓴다. MANUAL(승인으로 바뀜)은 자동 연결이 건드리지 않는다.
 */
public enum LinkMethod {
    PRODUCT("① 제품코드", "보험코드 9자리 = 표준코드 파일의 제품코드(개정후)"),
    REP("②-1 대표코드", "보험코드 9자리 = 대표코드의 4~12번째 자리"),
    PACK_OK("②-2 포장코드", "보험코드 9자리 = 포장 표준코드의 4~12번째 자리이고 업체명이 같음"),
    PACK_CHECK("②-2 확인 필요", "포장 표준코드로만 맞고 업체명이 다르거나 비교할 수 없음. 연결 변경 제안으로 처리"),
    NONE("③ 연결 없음", "표준코드 파일 어디에도 없음(점검 CHK-001 대상)"),
    MANUAL("승인으로 바꿈", "연결 변경 제안이 승인된 연결. 자동 연결이 덮어쓰지 않음");

    /** 화면·결과 표에 보여 주는 순서 */
    public static final List<LinkMethod> ORDER = List.of(PRODUCT, REP, PACK_OK, PACK_CHECK, NONE, MANUAL);

    private final String label;
    private final String meaning;

    LinkMethod(String label, String meaning) {
        this.label = label;
        this.meaning = meaning;
    }

    public String label() {
        return label;
    }

    public String meaning() {
        return meaning;
    }

    /** 자동으로 연결된 것(연결률에 넣는 것). 확인 필요·연결 없음은 빠진다. */
    public boolean linked() {
        return this == PRODUCT || this == REP || this == PACK_OK || this == MANUAL;
    }

    public static String labelOf(String method) {
        try {
            return valueOf(method).label;
        } catch (RuntimeException e) {
            return method;
        }
    }
}

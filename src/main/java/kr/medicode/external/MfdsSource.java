package kr.medicode.external;

import java.util.List;
import java.util.Map;

/** 식약처 공지를 받아 오는 곳. 실제로는 {@link MfdsClient}(공공데이터포털), 시험에서는 가짜를 넘긴다. */
@FunctionalInterface
public interface MfdsSource {

    /** source(SUPPLY·RECALL)의 전체 행을 원문 그대로. 실패하면 {@link MfdsException} */
    List<Map<String, Object>> fetch(String source);
}

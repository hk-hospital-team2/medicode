package kr.medicode.check;

import java.time.LocalDate;
import java.util.Map;

/**
 * 점검 한 번의 결과(CHECK-007). 재점검 구분(MDC-020): 신규·유지·재발(원인 값이 바뀌었거나 해소됐다 다시 나옴 → 미처리로)·해소.
 * byRule 은 규칙별 이번에 나온 건수(CHK-005는 품목 수), byFlag 는 CHK-003·004의 우선 표시별 건수("CHK-004 URGENT" 등).
 */
public record CheckRunResult(long runId, String triggerType, long versionId, LocalDate baseDate, int newCnt, int keepCnt,
                             int reopenCnt, int resolvedCnt, Map<String, Integer> byRule, Map<String, Integer> byFlag,
                             int chk005Groups, Map<String, Integer> successorBasis) {
}

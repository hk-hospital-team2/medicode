package kr.medicode.web;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 대시보드 위쪽 카드 숫자(MDC-024 ①). 모두 SQL로 센 값이다.
 * <ul>
 *   <li>itemCount: 원내코드 수(hospital_item)</li>
 *   <li>linkedCount: 지금 연결(is_current)이 있고 '연결 안 됨'(NONE)이 아닌 품목 수 → 연결률</li>
 *   <li>beforeNoticeCount: 허가 취소(CHK-003)·양도양수 종료(CHK-004) 중 공고 전에 바뀐 것(우선 검토 URGENT)으로 아직 미처리인 품목 수</li>
 *   <li>pendingProposals: 승인 대기 연결 변경 제안 수</li>
 *   <li>hasDemo: 가상(시연용) 품목·검토 대상이 섞여 있는지(MDC-028 표시용)</li>
 * </ul>
 */
public record DashboardCards(int itemCount, int linkedCount, int beforeNoticeCount, int pendingProposals,
                             boolean hasDemo) {

    /** 공식 코드 연결률(%, 소수 첫째 자리). 품목이 없으면 null. */
    public BigDecimal linkRate() {
        if (itemCount == 0) {
            return null;
        }
        return BigDecimal.valueOf(linkedCount * 100L).divide(BigDecimal.valueOf(itemCount), 1, RoundingMode.HALF_UP);
    }
}

package kr.medicode.web;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 규칙별 카드(MDC-024 ③). 재점검에서 해소(RESOLVED)된 것은 세지 않는다.
 * countByGroup 규칙(CHK-005)은 행이 아니라 그룹 수로 세고, 그룹 안에 미처리가 하나라도 있으면 미처리 그룹이다.
 *
 * @param total      건수(지금 걸려 있는 검토 대상)
 * @param openCount  미처리(status OPEN)
 * @param urgentOpen 미처리 중 우선 검토(priority_flag URGENT)
 */
public record RuleCard(String ruleId, String name, String priority, boolean countsInDashboard, boolean countByGroup,
                       int total, int openCount, int urgentOpen) {

    /** 처리율(%, 정수). 건수가 0이면 null. */
    public BigDecimal doneRate() {
        if (total == 0) {
            return null;
        }
        return BigDecimal.valueOf((total - openCount) * 100L).divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP);
    }
}

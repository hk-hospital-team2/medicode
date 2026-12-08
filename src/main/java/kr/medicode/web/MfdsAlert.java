package kr.medicode.web;

import java.time.LocalDate;

/**
 * 대시보드에 보이는 식약처 공지에 걸린 원내 품목 한 줄(MDC-027 ③). 해소되지 않은 EXT-001(공급중단)·EXT-002(회수) 검토 대상.
 *
 * @param noticeDate 공지 일자(공급중단은 보고일, 회수는 회수 명령일)
 * @param urgent     우선 검토(최근 1년 안 공지), 아니면 참고
 * @param open       아직 처리하지 않음
 */
public record MfdsAlert(long itemId, String hospCode, String ingredient, String ruleId, LocalDate noticeDate,
                        String productName, String reason, boolean urgent, boolean open) {

    public String sourceLabel() {
        return "EXT-001".equals(ruleId) ? "공급중단" : "회수·판매중지";
    }
}

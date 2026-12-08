package kr.medicode.web;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 최근 재점검 한 번(MDC-024 ④, check_run). baseDate 는 기준 표준코드 판의 기준일(MDC-029). */
public record LatestRun(long runId, String triggerType, LocalDateTime startedAt, LocalDateTime finishedAt,
                        LocalDate baseDate, int newCnt, int keepCnt, int reopenCnt, int resolvedCnt) {

    /** 계기를 화면 말로. */
    public String triggerLabel() {
        return switch (triggerType) {
            case "LOAD" -> "자동(판 적재·판 바꿈·공고 병합)";
            case "APPROVE" -> "연결 변경 승인";
            case "MFDS" -> "식약처 수집";
            case "MANUAL" -> "직접 실행";
            default -> triggerType;
        };
    }
}

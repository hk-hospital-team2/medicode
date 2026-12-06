package kr.medicode.stdcode;

import java.time.LocalDate;

/**
 * 현재 표준코드 판이 바뀌었다(MDC-003 ④). 자동 연결(MDC-010)·재점검(MDC-020)은 이 이벤트를 받아 시작한다.
 * 적재 작업은 트랜잭션 밖에서 끝나므로 {@code @EventListener} 로 받는다. 예) {@code @EventListener void on(StdVersionActivatedEvent e)}
 */
public record StdVersionActivatedEvent(long versionId, LocalDate baseDate) {
}

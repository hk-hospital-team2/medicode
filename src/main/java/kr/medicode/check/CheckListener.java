package kr.medicode.check;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import kr.medicode.stdcode.StdVersionActivatedEvent;

/**
 * 현재 표준코드 판이 바뀌면 자동 연결(순서 1) 다음에 점검을 다시 돌린다(MDC-003 ④ → MDC-013~016, 재점검 LOAD).
 * 실패해도 판 바꾸기·자동 연결은 그대로 두고, 화면의 [다시 점검]으로 돌릴 수 있다.
 */
@Component
public class CheckListener {

    private static final Logger log = LoggerFactory.getLogger(CheckListener.class);

    private final CheckService service;

    public CheckListener(CheckService service) {
        this.service = service;
    }

    @Order(2)
    @TransactionalEventListener(fallbackExecution = true)
    public void on(StdVersionActivatedEvent e) {
        try {
            CheckRunResult r = service.runAlone("LOAD", e.versionId());
            log.info("현재 판 {} 으로 점검: {} / 신규 {}, 유지 {}, 재발 {}, 해소 {}", e.baseDate(), r.byRule(), r.newCnt(),
                    r.keepCnt(), r.reopenCnt(), r.resolvedCnt());
        } catch (RuntimeException ex) {
            log.warn("현재 판이 바뀐 뒤 점검 실패 versionId={}", e.versionId(), ex);
        }
    }
}

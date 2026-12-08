package kr.medicode.check;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import kr.medicode.common.Concurrency;
import kr.medicode.item.ItemsMergedEvent;
import kr.medicode.stdcode.StdVersionActivatedEvent;

/**
 * 현재 표준코드 판이 바뀌면 자동 연결(순서 1) 다음에 점검을 다시 돌린다(MDC-003 ④ → MDC-013~016, 재점검 LOAD).
 * 입찰 공고를 병합한 뒤에도 같은 순서로 돌린다(MDC-020 적재 뒤 자동 재점검). 승인 뒤 재점검은 ProposalService 가 한 트랜잭션 안에서 한다.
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
            CheckRunResult r = Concurrency.retry(() -> service.runAlone("LOAD", e.versionId()));
            log.info("현재 판 {} 으로 점검: {} / 신규 {}, 유지 {}, 재발 {}, 해소 {}", e.baseDate(), r.byRule(), r.newCnt(),
                    r.keepCnt(), r.reopenCnt(), r.resolvedCnt());
        } catch (RuntimeException ex) {
            log.warn("현재 판이 바뀐 뒤 점검 실패 versionId={}", e.versionId(), ex);
        }
    }

    /** 입찰 공고 병합 뒤: 자동 연결(순서 1) 다음에 현재 판으로 재점검(LOAD). 현재 판이 없으면 건너뛴다 */
    @Order(2)
    @TransactionalEventListener(fallbackExecution = true)
    public void on(ItemsMergedEvent e) {
        try {
            CheckRunResult r = Concurrency.retry(() -> service.runAlone("LOAD", null));
            log.info("{}년 공고 병합 뒤 점검: 신규 {}, 유지 {}, 재발 {}, 해소 {}", e.year(), r.newCnt(), r.keepCnt(),
                    r.reopenCnt(), r.resolvedCnt());
        } catch (CheckException ex) {
            log.info("{}년 공고 병합 뒤 점검 건너뜀: {}", e.year(), ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("{}년 공고 병합 뒤 점검 실패", e.year(), ex);
        }
    }
}

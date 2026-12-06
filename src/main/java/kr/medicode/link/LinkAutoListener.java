package kr.medicode.link;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import kr.medicode.item.ItemsMergedEvent;
import kr.medicode.stdcode.StdVersionActivatedEvent;

/**
 * 현재 표준코드 판이 바뀌면 자동 연결을 다시 돌린다(MDC-003 ④ → MDC-010).
 * 판을 바꾼 트랜잭션이 끝난 뒤 따로 돈다(적재 작업처럼 트랜잭션 밖에서 바뀌면 바로). 실패해도 판 바꾸기는 그대로 두고,
 * 화면의 [자동 연결]로 다시 돌릴 수 있다. 점검(CheckListener, 순서 2)보다 먼저 돈다.
 */
@Component
public class LinkAutoListener {

    private static final Logger log = LoggerFactory.getLogger(LinkAutoListener.class);

    private final LinkAutoService service;

    public LinkAutoListener(LinkAutoService service) {
        this.service = service;
    }

    @Order(1)
    @TransactionalEventListener(fallbackExecution = true)
    public void on(StdVersionActivatedEvent e) {
        try {
            LinkRunResult r = service.runAlone(e.versionId());
            log.info("현재 판 {} 으로 자동 연결: {}개 중 자동 연결 {}, 확인 필요 {}, 연결 없음 {}", e.baseDate(), r.total(),
                    r.autoLinked(), r.packCheck(), r.none());
        } catch (RuntimeException ex) {
            log.warn("현재 판이 바뀐 뒤 자동 연결 실패 versionId={}", e.versionId(), ex);
        }
    }

    /** 입찰 공고 병합 뒤: 새로 생기거나 바뀐 원내 품목을 현재 판으로 다시 연결한다. 현재 판이 없으면 건너뛴다 */
    @Order(1)
    @TransactionalEventListener(fallbackExecution = true)
    public void on(ItemsMergedEvent e) {
        try {
            LinkRunResult r = service.runAlone(null);
            log.info("{}년 공고 병합 뒤 자동 연결: {}개 중 자동 연결 {}, 확인 필요 {}, 연결 없음 {}", e.year(), r.total(),
                    r.autoLinked(), r.packCheck(), r.none());
        } catch (LinkException ex) {
            log.info("{}년 공고 병합 뒤 자동 연결 건너뜀: {}", e.year(), ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("{}년 공고 병합 뒤 자동 연결 실패", e.year(), ex);
        }
    }
}

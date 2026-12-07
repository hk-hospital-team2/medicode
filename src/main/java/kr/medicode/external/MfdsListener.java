package kr.medicode.external;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import kr.medicode.item.ItemsMergedEvent;
import kr.medicode.stdcode.StdVersionActivatedEvent;

/**
 * 현재 표준코드 판이 바뀌거나 입찰 공고를 병합하면, 자동 연결(순서 1)·점검(순서 2) 다음에 저장된 식약처 공지로 다시 대조한다(순서 3).
 * API는 부르지 않는다. 저장된 공지가 없으면 건너뛰고, 실패해도 앞 작업은 그대로 둔다(식약처 탭의 [다시 대조]로 돌릴 수 있다).
 */
@Component
public class MfdsListener {

    private static final Logger log = LoggerFactory.getLogger(MfdsListener.class);

    private final MfdsService service;

    public MfdsListener(MfdsService service) {
        this.service = service;
    }

    @Order(3)
    @TransactionalEventListener(fallbackExecution = true)
    public void on(StdVersionActivatedEvent e) {
        rematch("현재 판 " + e.baseDate());
    }

    @Order(3)
    @TransactionalEventListener(fallbackExecution = true)
    public void on(ItemsMergedEvent e) {
        rematch(e.year() + "년 공고 병합");
    }

    private void rematch(String why) {
        try {
            if (!service.hasNotices()) {
                return;
            }
            MfdsViews.MatchResult r = service.rematchAlone();
            log.info("{} 뒤 식약처 공지 다시 대조: 걸린 원내 품목 {} (신규 {}, 유지 {}, 재발 {}, 해소 {})", why, r.matchedItems(),
                    r.newCnt(), r.keepCnt(), r.reopenCnt(), r.resolvedCnt());
        } catch (MfdsException ex) {
            log.info("{} 뒤 식약처 공지 다시 대조 건너뜀: {}", why, ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("{} 뒤 식약처 공지 다시 대조 실패", why, ex);
        }
    }
}

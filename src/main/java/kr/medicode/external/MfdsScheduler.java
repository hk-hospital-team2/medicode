package kr.medicode.external;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 식약처 공지를 하루 한 번 정한 시각에 받는다(MDC-027 ①·④). 시각은 application.yml medicode.mfds.cron(기본 매일 06:00,
 * "-" 이면 끔). 인증 키가 없으면 건너뛴다. 실패하면 기록만 남기고 다음 날 다시 받는다([지금 수집]으로 바로 다시 받을 수도 있다).
 */
@Component
@EnableScheduling
public class MfdsScheduler {

    private static final Logger log = LoggerFactory.getLogger(MfdsScheduler.class);

    private final MfdsService service;

    public MfdsScheduler(MfdsService service) {
        this.service = service;
    }

    @Scheduled(cron = "${medicode.mfds.cron:0 0 6 * * *}", zone = "Asia/Seoul")
    public void daily() {
        if (!service.enabled()) {
            log.info("식약처 수집 건너뜀: 공공데이터포털 인증 키(PUBLIC_API_KEY)가 없음");
            return;
        }
        try {
            MfdsViews.CollectResult r = service.collect("SCHEDULE", null);
            log.info("식약처 정한 시각 수집: 공급중단 {} · 회수 {} 행, 새로 저장 {}, 걸린 원내 품목 {}", r.supplyTotal(),
                    r.recallTotal(), r.inserted(), r.matchedItems());
        } catch (MfdsException e) {
            log.warn("식약처 정한 시각 수집 실패: {}", e.getMessage());
        }
    }
}

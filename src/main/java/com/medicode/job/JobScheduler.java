package com.medicode.job;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.Job;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 매일 정해진 시각에 식약처 수집 작업(mfdsJob)을 실행한다 (기본 06:00, medicode.mfds.cron). */
@Component
public class JobScheduler {

    private static final Logger log = LoggerFactory.getLogger(JobScheduler.class);
    private final JobService jobs;
    private final Job mfdsJob;

    public JobScheduler(JobService jobs, @Qualifier(JobService.MFDS) Job mfdsJob) {
        this.jobs = jobs;
        this.mfdsJob = mfdsJob;
    }

    @Scheduled(cron = "${medicode.mfds.cron:0 0 6 * * *}")
    public void dailyMfds() {
        try {
            log.info("식약처 수집: {}", jobs.run(mfdsJob, Map.of("loginId", "")));
        } catch (Exception e) {
            log.warn("식약처 수집 실패: {}", e.getMessage());
        }
    }
}

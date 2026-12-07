package com.medicode.job;

import com.medicode.auth.AppUser;
import com.medicode.auth.UserMapper;
import com.medicode.check.CheckModels.CheckRun;
import com.medicode.check.CheckService;
import com.medicode.mfds.MfdsService;
import com.medicode.sample.SampleDataService;
import com.medicode.stdcode.StdService;
import java.nio.file.Path;
import java.time.LocalDate;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Spring Batch 작업 정의 (MDC-003·004·027). 단계마다 실행 기록이 BATCH_STEP_EXECUTION에 남고,
 * 실패한 실행은 같은 입력으로 재실행할 수 있다.
 * <ul>
 *   <li>stdLoadJob: 표준코드 적재·비교 → (가장 늦은 판이면) 자동 재점검</li>
 *   <li>mfdsJob: 식약처 공급중단·회수 수집·대조 → 자동 재점검</li>
 *   <li>sampleLoadJob: 표준코드 → 입찰 내역서 → 제조사 변경 → 자동 재점검</li>
 * </ul>
 * 마지막 단계의 설명(EXIT_MESSAGE)에 앞 단계 결과를 이어 붙여 화면 실행 기록에 한 줄로 보이게 한다.
 */
@Configuration
public class BatchJobs {

    private static final String SUMMARY = "summary";

    @Bean
    public Job stdLoadJob(JobRepository repo, PlatformTransactionManager tx, StdService std, CheckService checks, UserMapper users) {
        Step load = new StepBuilder("표준코드 적재·비교", repo).tasklet((contribution, ctx) -> {
            JobParameters p = params(ctx);
            AppUser user = user(users, p);
            StdService.LoadResult r = std.loadFile(Path.of(p.getString("filePath")), p.getString("fileName"),
                LocalDate.parse(p.getString("baseDate")), user);
            jobContext(ctx).putString("current", String.valueOf(r.current()));
            return done(contribution, ctx, r.message());
        }, tx).build();
        Step recheck = new StepBuilder("자동 재점검", repo).tasklet((contribution, ctx) -> {
            JobParameters p = params(ctx);
            boolean current = Boolean.parseBoolean(jobContext(ctx).getString("current", "false"));
            if (!current || !"true".equals(p.getString("autoRecheck"))) {
                return done(contribution, ctx, "재점검 안 함 (점검 기준 판이 아님)");
            }
            CheckRun run = checks.recheck("표준코드 적재 후 자동 재점검 (" + p.getString("baseDate") + ")", user(users, p));
            return done(contribution, ctx, recheckText(run));
        }, tx).build();
        return new JobBuilder(JobService.STD_LOAD, repo).start(load).next(recheck).build();
    }

    @Bean
    public Job mfdsJob(JobRepository repo, PlatformTransactionManager tx, MfdsService mfds, CheckService checks, UserMapper users) {
        Step collect = new StepBuilder("식약처 수집·대조", repo).tasklet((contribution, ctx) -> {
            MfdsService.Result r = mfds.collectAndMatch(user(users, params(ctx)));
            jobContext(ctx).putString("skipped", String.valueOf(r.skipped()));
            if (r.skipped()) {
                contribution.setExitStatus(ExitStatus.NOOP.addExitDescription(r.message()));
                jobContext(ctx).putString(SUMMARY, r.message());
                return RepeatStatus.FINISHED;
            }
            return done(contribution, ctx, r.message());
        }, tx).build();
        Step recheck = new StepBuilder("자동 재점검", repo).tasklet((contribution, ctx) -> {
            if (Boolean.parseBoolean(jobContext(ctx).getString("skipped", "false"))) {
                contribution.setExitStatus(ExitStatus.NOOP.addExitDescription(jobContext(ctx).getString(SUMMARY, "")));
                return RepeatStatus.FINISHED;
            }
            CheckRun run = checks.recheck("식약처 수집 후 재점검", user(users, params(ctx)));
            return done(contribution, ctx, recheckText(run));
        }, tx).build();
        return new JobBuilder(JobService.MFDS, repo).start(collect).next(recheck).build();
    }

    @Bean
    public Job sampleLoadJob(JobRepository repo, PlatformTransactionManager tx, SampleDataService sample, CheckService checks,
                             StdService std, UserMapper users) {
        Step stdStep = new StepBuilder("표준코드 적재·비교", repo)
            .tasklet((c, ctx) -> done(c, ctx, sample.loadStdFiles(user(users, params(ctx)))), tx).build();
        Step noticeStep = new StepBuilder("입찰 내역서 적재·병합", repo)
            .tasklet((c, ctx) -> done(c, ctx, sample.loadNotices(user(users, params(ctx)))), tx).build();
        Step makerStep = new StepBuilder("제조사 변경 적재", repo)
            .tasklet((c, ctx) -> done(c, ctx, sample.loadMaker(user(users, params(ctx)))), tx).build();
        Step recheck = new StepBuilder("자동 재점검", repo).tasklet((c, ctx) -> {
            CheckRun run = checks.recheck("샘플 일괄 적재 후 자동 재점검", user(users, params(ctx)));
            std.refreshLatestCompare();   // 병원 목록이 생긴 뒤 "병원 품목 영향" 숫자를 다시 계산
            return done(c, ctx, recheckText(run));
        }, tx).build();
        return new JobBuilder(JobService.SAMPLE, repo).start(stdStep).next(noticeStep).next(makerStep).next(recheck).build();
    }

    // ---- 공통 ----

    private static RepeatStatus done(StepContribution contribution, ChunkContext ctx, String message) {
        ExecutionContext jc = jobContext(ctx);
        String prev = jc.getString(SUMMARY, "");
        String summary = prev.isEmpty() ? message : prev + " · " + message;
        jc.putString(SUMMARY, summary);
        contribution.setExitStatus(ExitStatus.COMPLETED.addExitDescription(summary));
        return RepeatStatus.FINISHED;
    }

    private static String recheckText(CheckRun run) {
        return run == null ? "재점검 건너뜀 (자료 없음)"
            : "재점검 신규 " + run.cntNew + " · 유지 " + run.cntKeep + " · 재발 " + run.cntReopen + " · 해소 " + run.cntResolved;
    }

    private static JobParameters params(ChunkContext ctx) {
        return ctx.getStepContext().getStepExecution().getJobParameters();
    }

    private static ExecutionContext jobContext(ChunkContext ctx) {
        return ctx.getStepContext().getStepExecution().getJobExecution().getExecutionContext();
    }

    private static AppUser user(UserMapper users, JobParameters p) {
        String id = p.getString("loginId");
        return id == null || id.isBlank() ? null : users.findByLoginId(id);
    }
}

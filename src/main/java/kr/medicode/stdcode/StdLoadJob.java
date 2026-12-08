package kr.medicode.stdcode;

import java.nio.file.Path;

import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.batch.MyBatisBatchItemWriter;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 표준코드 적재 Spring Batch 작업(MDC-003). 파일 한 개 = 작업 한 번.
 * CSV 줄 읽기(cp949) → 행으로 바꾸기(형식이 틀린 줄은 건너뜀) → MyBatis로 1,000행씩 넣기.
 * 실행 기록은 BATCH_* 테이블에 남고, 작업 인자 versionId 로 판과 이어진다.
 */
@Component
public class StdLoadJob {

    public static final String JOB_NAME = "stdCodeLoadJob";
    static final int CHUNK_SIZE = 1000;

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    private final SqlSessionFactory sqlSessionFactory;

    public StdLoadJob(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                      SqlSessionFactory sqlSessionFactory) {
        this.jobRepository = jobRepository;
        this.transactionManager = transactionManager;
        this.sqlSessionFactory = sqlSessionFactory;
    }

    public Job create(long versionId, Path file) {
        MyBatisBatchItemWriter<StdCodeLoadRow> writer = new MyBatisBatchItemWriter<>();
        writer.setSqlSessionFactory(sqlSessionFactory);
        writer.setStatementId(StdLoadMapper.class.getName() + ".insertStdCode");
        writer.setAssertUpdates(false);
        writer.afterPropertiesSet();

        Step step = new StepBuilder("stdCodeLoadStep", jobRepository)
                .<StdCsvLine, StdCodeLoadRow>chunk(CHUNK_SIZE)
                .transactionManager(transactionManager)
                .reader(new StdCsvLineReader(file))
                .processor(line -> StdCsvFormat.toRow(versionId, line))   // null 이면 건너뜀(filter 수로 셈)
                .writer(writer)
                .build();
        return new JobBuilder(JOB_NAME, jobRepository).start(step).build();
    }
}

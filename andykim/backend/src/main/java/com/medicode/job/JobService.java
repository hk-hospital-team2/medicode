package com.medicode.job;

import com.medicode.common.BusinessException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 자동 작업 실행 (Spring Batch JDBC, MDC-003). 실행 기록과 재실행 정보는 BATCH_* 테이블에 남는다.
 * 화면의 "자동 작업 실행 기록"은 BATCH_JOB_EXECUTION을 읽어 보여 준다.
 */
@Service
public class JobService {

    public static final String STD_LOAD = "stdLoadJob";
    public static final String MFDS = "mfdsJob";
    public static final String SAMPLE = "sampleLoadJob";

    private static final Map<String, String> LABELS = Map.of(
        STD_LOAD, "표준코드 적재·비교", MFDS, "식약처 수집", SAMPLE, "샘플 일괄 적재");
    private static final Logger log = LoggerFactory.getLogger(JobService.class);
    /** LAST_ID·LAST_STATUS: 같은 작업 인스턴스의 가장 최근 실행 (재실행하면 같은 인스턴스에 새 실행이 생긴다). */
    private static final String SELECT = "SELECT e.JOB_EXECUTION_ID, i.JOB_NAME, e.START_TIME, e.END_TIME, e.STATUS, e.EXIT_CODE, e.EXIT_MESSAGE, "
        + "x.JOB_EXECUTION_ID AS LAST_ID, x.STATUS AS LAST_STATUS "
        + "FROM BATCH_JOB_EXECUTION e JOIN BATCH_JOB_INSTANCE i ON i.JOB_INSTANCE_ID = e.JOB_INSTANCE_ID "
        + "JOIN BATCH_JOB_EXECUTION x ON x.JOB_EXECUTION_ID = (SELECT MAX(y.JOB_EXECUTION_ID) FROM BATCH_JOB_EXECUTION y "
        + "WHERE y.JOB_INSTANCE_ID = e.JOB_INSTANCE_ID) ";

    private final JobOperator operator;
    private final JobRepository repository;
    private final JdbcTemplate jdbc;

    public JobService(JobOperator operator, JobRepository repository, JdbcTemplate jdbc) {
        this.operator = operator;
        this.repository = repository;
        this.jdbc = jdbc;
    }

    /** 작업을 실행하고 끝날 때까지 기다린다. 실패하면 화면에 보여 줄 오류로 바꾼다. */
    public String run(Job job, Map<String, String> params) {
        try {
            JobExecution ex = operator.start(job, toParams(params));
            return result(ex);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(job.getName() + " 실행 실패: " + e.getMessage());
        }
    }

    /** 오래 걸리는 작업(샘플 일괄 적재)은 별도 스레드에서 돌린다. 진행은 실행 기록에서 본다. */
    public void runAsync(Job job, Map<String, String> params) {
        Thread t = new Thread(() -> {
            try {
                operator.start(job, toParams(params));
            } catch (Exception e) {
                log.warn("{} 실행 실패", job.getName(), e);
            }
        }, job.getName());
        t.setDaemon(true);
        t.start();
    }

    /** 실패한 실행을 같은 입력으로 다시 실행한다 (Spring Batch 재실행). */
    public String restart(long executionId) {
        JobExecution ex = repository.getJobExecution(executionId);
        if (ex == null || ex.getStatus() != BatchStatus.FAILED) {
            throw new BusinessException("실패한 실행만 다시 실행할 수 있습니다.");
        }
        // 이미 재실행한 실패 기록이면 Spring Batch가 거부하므로 먼저 알기 쉽게 안내한다
        Map<String, Object> last = jdbc.queryForMap("SELECT x.JOB_EXECUTION_ID AS ID, x.STATUS AS STATUS FROM BATCH_JOB_EXECUTION x "
            + "WHERE x.JOB_EXECUTION_ID = (SELECT MAX(y.JOB_EXECUTION_ID) FROM BATCH_JOB_EXECUTION y WHERE y.JOB_INSTANCE_ID = "
            + "(SELECT JOB_INSTANCE_ID FROM BATCH_JOB_EXECUTION WHERE JOB_EXECUTION_ID = ?))", executionId);
        long lastId = ((Number) last.get("ID")).longValue();
        if (lastId != executionId) {
            throw new BusinessException("COMPLETED".equals(last.get("STATUS"))
                ? "이미 재실행해서 성공한 작업입니다 (실행 #" + lastId + "). 다시 돌리려면 새로 실행하세요."
                : "이 실행은 이미 다시 실행했습니다. 가장 최근 실행(#" + lastId + ")의 재실행 버튼을 쓰세요.");
        }
        try {
            return result(operator.restart(ex));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            if ("JobInstanceAlreadyCompleteException".equals(e.getClass().getSimpleName())) {
                throw new BusinessException("이미 성공으로 끝난 작업이라 재실행할 수 없습니다. 다시 돌리려면 새로 실행하세요.");
            }
            throw new BusinessException("재실행 실패: " + shortMessage(e.getMessage()));
        }
    }

    private static String result(JobExecution ex) {
        if (ex.getStatus() == BatchStatus.FAILED) {
            throw new BusinessException(shortMessage(ex.getExitStatus().getExitDescription()));
        }
        return ex.getExitStatus().getExitDescription();
    }

    private static org.springframework.batch.core.job.parameters.JobParameters toParams(Map<String, String> params) {
        JobParametersBuilder b = new JobParametersBuilder();
        params.forEach((k, v) -> b.addString(k, v == null ? "" : v));
        b.addLocalDateTime("requestedAt", LocalDateTime.now());   // 실행마다 새 인스턴스
        return b.toJobParameters();
    }

    public List<JobRun> recent(int limit) {
        return jdbc.query(SELECT + "ORDER BY e.JOB_EXECUTION_ID DESC LIMIT ?", (rs, i) -> map(rs), limit);
    }

    public JobRun last(String jobName) {
        List<JobRun> l = jdbc.query(SELECT + "WHERE i.JOB_NAME = ? ORDER BY e.JOB_EXECUTION_ID DESC LIMIT 1", (rs, i) -> map(rs), jobName);
        return l.isEmpty() ? null : l.get(0);
    }

    public JobRun lastSuccess(String jobName) {
        List<JobRun> l = jdbc.query(SELECT + "WHERE i.JOB_NAME = ? AND e.STATUS = 'COMPLETED' AND e.EXIT_CODE = 'COMPLETED' "
            + "ORDER BY e.JOB_EXECUTION_ID DESC LIMIT 1", (rs, i) -> map(rs), jobName);
        return l.isEmpty() ? null : l.get(0);
    }

    public boolean running(String jobName) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM BATCH_JOB_EXECUTION e JOIN BATCH_JOB_INSTANCE i "
            + "ON i.JOB_INSTANCE_ID = e.JOB_INSTANCE_ID WHERE i.JOB_NAME = ? AND e.STATUS IN ('STARTING', 'STARTED')", Integer.class, jobName);
        return n != null && n > 0;
    }

    /** 서버가 꺼지며 "실행 중"으로 남은 기록을 실패로 바꿔 재실행할 수 있게 한다. */
    @EventListener(ApplicationReadyEvent.class)
    public void closeStale() {
        String msg = "서버 종료로 중단됨";
        jdbc.update("UPDATE BATCH_STEP_EXECUTION SET STATUS = 'FAILED', EXIT_CODE = 'FAILED', EXIT_MESSAGE = ?, END_TIME = NOW(6) "
            + "WHERE STATUS IN ('STARTING', 'STARTED')", msg);
        jdbc.update("UPDATE BATCH_JOB_EXECUTION SET STATUS = 'FAILED', EXIT_CODE = 'FAILED', EXIT_MESSAGE = ?, END_TIME = NOW(6) "
            + "WHERE STATUS IN ('STARTING', 'STARTED')", msg);
    }

    private static JobRun map(java.sql.ResultSet rs) throws java.sql.SQLException {
        JobRun r = new JobRun();
        r.runId = rs.getLong("JOB_EXECUTION_ID");
        r.jobKey = rs.getString("JOB_NAME");
        r.jobName = LABELS.getOrDefault(r.jobKey, r.jobKey);
        java.sql.Timestamp s = rs.getTimestamp("START_TIME");
        java.sql.Timestamp e = rs.getTimestamp("END_TIME");
        r.startedAt = s == null ? null : s.toLocalDateTime();
        r.finishedAt = e == null ? null : e.toLocalDateTime();
        String status = rs.getString("STATUS");
        String exit = rs.getString("EXIT_CODE");
        r.status = switch (status == null ? "" : status) {
            case "COMPLETED" -> ExitStatus.NOOP.getExitCode().equals(exit) ? "건너뜀" : "성공";
            case "FAILED", "ABANDONED" -> "실패";
            case "STARTING", "STARTED" -> "실행 중";
            default -> status;
        };
        r.message = "실패".equals(r.status) ? shortMessage(rs.getString("EXIT_MESSAGE")) : rs.getString("EXIT_MESSAGE");
        long lastId = rs.getLong("LAST_ID");
        boolean superseded = "실패".equals(r.status) && lastId != r.runId;
        if (superseded) {
            // 같은 입력으로 이미 다시 실행한 실패 기록: 버튼을 숨기고 결과를 알려 준다
            String last = rs.getString("LAST_STATUS");
            r.status = "COMPLETED".equals(last) ? "재실행 성공" : "재실행함";
            r.message = "재실행(#" + lastId + ")" + ("COMPLETED".equals(last) ? "으로 해결" : "") + " · 원래 오류: " + r.message;
        }
        r.restartable = "실패".equals(r.status);
        return r;
    }

    /**
     * 예외 내용에서 사람이 읽을 메시지만 남긴다 (클래스 이름·스택 제거).
     * 첫 줄이 비면(MyBatis 오류처럼) "Cause:" 줄에서 마지막 원인 문장을 꺼낸다.
     */
    static String shortMessage(String desc) {
        if (desc == null || desc.isBlank()) {
            return "";
        }
        String first = desc.lines().findFirst().orElse("");
        int i = first.indexOf("Exception: ");
        String msg = i >= 0 ? first.substring(i + "Exception: ".length()).trim() : first.trim();
        if (msg.isEmpty() || msg.startsWith("###")) {
            msg = desc.lines().filter(l -> l.contains("Cause:")).findFirst()
                .map(l -> l.substring(l.indexOf("Cause:") + "Cause:".length()).trim()).orElse(msg);
        }
        // 앞에 붙은 예외 클래스 이름(org.x.FooException: )과 연결 번호((conn=97) )를 지운다
        String prev;
        do {
            prev = msg;
            msg = msg.replaceFirst("^[\\w.$]+(Exception|Error|Truncation)[\\w$]*:\\s*", "").replaceFirst("^\\(conn=\\d+\\)\\s*", "");
        } while (!msg.equals(prev));
        return msg;
    }

    public static class JobRun {
        public Long runId;
        public String jobKey;
        public String jobName;
        public LocalDateTime startedAt;
        public LocalDateTime finishedAt;
        public String status;
        public String message;
        public boolean restartable;
    }
}

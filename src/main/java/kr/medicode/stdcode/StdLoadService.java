package kr.medicode.stdcode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.common.MedicodeProperties;

/**
 * 표준코드 판 적재·현재 판 관리(MDC-003).
 * <ol>
 *   <li>prepare: 기준일 중복·머리글(22열)을 확인하고 파일을 data-dir/uploads 에 둔 뒤 판 행을 만든다.</li>
 *   <li>run: Spring Batch 작업으로 행을 넣고, 끝나면 행 수·건너뛴 수를 적고 더 새 판이면 현재 판으로 바꾼다.</li>
 * </ol>
 * 31만 행 적재는 시간이 걸려 화면에서는 run 을 배경 스레드로 돌린다. 한 번에 하나만 적재한다.
 */
@Service
public class StdLoadService {

    private static final Logger log = LoggerFactory.getLogger(StdLoadService.class);
    private static final Pattern DATE_IN_NAME = Pattern.compile("(20\\d{2})-?(\\d{2})-?(\\d{2})");

    /** 적재를 시작할 때 넘겨받는 값. */
    public record Ticket(long versionId, LocalDate baseDate, Path file) {
    }

    /** 적재 결과. status 는 Spring Batch 상태(COMPLETED, FAILED 등). compared 는 바로 앞 판과의 비교(없으면 null). */
    public record Result(long versionId, String status, long written, long skipped, boolean madeCurrent,
                         StdCompare compared) {
    }

    private final StdLoadMapper mapper;
    private final StdLoadJob jobs;
    private final JobOperator jobOperator;
    private final JobRepository jobRepository;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final StdCompareService compare;
    private final Path uploadDir;
    private final AtomicBoolean running = new AtomicBoolean();
    /** 지금 적재 중인 판(0이면 없음). 작업이 끝나도 행 수를 적기 전까지는 '적재 중'으로 보인다. */
    private final AtomicLong runningVersion = new AtomicLong();

    public StdLoadService(StdLoadMapper mapper, StdLoadJob jobs, JobOperator jobOperator, JobRepository jobRepository,
                          AuditService audit, ApplicationEventPublisher events, StdCompareService compare,
                          MedicodeProperties properties) {
        this.mapper = mapper;
        this.jobs = jobs;
        this.jobOperator = jobOperator;
        this.jobRepository = jobRepository;
        this.audit = audit;
        this.events = events;
        this.compare = compare;
        this.uploadDir = Path.of(properties.dataDir(), "uploads");
    }

    /** 파일 이름에서 기준일을 찾는다(예: std_code_20260831.csv → 2026-08-31). 없으면 empty. */
    public static Optional<LocalDate> guessBaseDate(String fileName) {
        if (fileName == null) {
            return Optional.empty();
        }
        Matcher m = DATE_IN_NAME.matcher(fileName);
        while (m.find()) {
            try {
                return Optional.of(LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                        Integer.parseInt(m.group(3))));
            } catch (RuntimeException ignored) {
                // 날짜가 아닌 숫자는 다음 후보로
            }
        }
        return Optional.empty();
    }

    @Transactional
    public Ticket prepare(InputStream in, String originalName, LocalDate baseDate) throws IOException {
        LocalDate date = baseDate != null ? baseDate : guessBaseDate(originalName).orElse(null);
        if (date == null) {
            throw new StdLoadException(HttpStatus.BAD_REQUEST, "기준일을 넣어 주세요. 파일 이름에서 날짜를 찾지 못했습니다.");
        }
        if (!running.compareAndSet(false, true)) {
            throw new StdLoadException(HttpStatus.CONFLICT, "다른 표준코드 적재가 진행 중입니다. 끝난 뒤 다시 올려 주세요.");
        }
        Path copied = null;
        try {
            if (mapper.existsBaseDate(date)) {
                throw new StdLoadException(HttpStatus.CONFLICT,
                        "기준일 " + date + " 판은 이미 적재되어 있습니다. 같은 판은 다시 올릴 수 없습니다.");
            }
            Files.createDirectories(uploadDir);
            Path file = uploadedFile(date);
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            copied = file;

            List<String> problems = checkHeader(file);
            if (!problems.isEmpty()) {
                throw new StdLoadException(HttpStatus.BAD_REQUEST,
                        "열 이름·개수가 기존 형식과 달라 적재하지 않았습니다.", problems);
            }
            problems = checkCodes(file);
            if (!problems.isEmpty()) {
                throw new StdLoadException(HttpStatus.BAD_REQUEST, "표준코드 값이 원본과 달라 적재하지 않았습니다.", problems);
            }
            copied = null;   // 여기부터는 판이 생기므로 다시 실행(rerun)에 쓸 파일을 남긴다
            String name = displayName(originalName);
            mapper.insertVersion(date, name, currentLogin());
            long versionId = mapper.findVersionId(date);
            audit.record("STD_LOAD_START", "STD_VERSION", String.valueOf(versionId), "기준일 " + date + ", 파일 " + name);
            return new Ticket(versionId, date, file);
        } catch (IOException | RuntimeException e) {
            running.set(false);
            if (copied != null) {   // 확인에서 막히거나 읽다 실패한 파일은 남기지 않는다
                Files.deleteIfExists(copied);
            }
            throw e;
        }
    }

    /**
     * 끝나지 않은 판을 다시 적재한다(HIST-004). 같은 판(versionId)으로 작업을 다시 시작하면 Spring Batch가
     * 실패한 실행을 이어받아, 마지막으로 저장된 1,000행 묶음 다음 줄부터 읽는다. 이미 들어간 행은 다시 넣지 않는다.
     * 앱이 적재 도중 꺼져 '적재 중'으로 남은 실행은 먼저 실패로 정리한 뒤 이어서 돌린다.
     * 반환한 Ticket 을 {@link #run} 에 넘긴다(prepare 와 같다).
     */
    public Ticket prepareRerun(long versionId) {
        if (!running.compareAndSet(false, true)) {
            throw new StdLoadException(HttpStatus.CONFLICT, "다른 표준코드 적재가 진행 중입니다. 끝난 뒤 다시 실행해 주세요.");
        }
        try {
            StdVersion v = mapper.findVersion(versionId)
                    .orElseThrow(() -> new StdLoadException(HttpStatus.NOT_FOUND, "그런 판이 없습니다."));
            String last = mapper.lastJobStatus(versionId).orElse(null);
            if ("COMPLETED".equals(last)) {
                throw new StdLoadException(HttpStatus.CONFLICT, "기준일 " + v.baseDate() + " 판은 적재가 이미 끝났습니다.");
            }
            if (last == null && v.rowCount() > 0) {
                throw new StdLoadException(HttpStatus.CONFLICT, "기준일 " + v.baseDate()
                        + " 판은 적재 작업 없이 넣은 판(시연용 발판 데이터)이라 다시 실행할 것이 없습니다.");
            }
            Path file = uploadedFile(v.baseDate());
            if (!Files.isRegularFile(file)) {
                throw new StdLoadException(HttpStatus.CONFLICT, "처음 올린 파일(" + file.getFileName()
                        + ")이 서버에 없어 다시 실행할 수 없습니다. data/raw/uploads 에 같은 이름으로 다시 두고 실행해 주세요.");
            }
            if ("STARTING".equals(last) || "STARTED".equals(last)) {
                recoverInterrupted(versionId);
            }
            audit.record("STD_LOAD_RERUN", "STD_VERSION", String.valueOf(versionId),
                    "기준일 " + v.baseDate() + ", 이전 상태 " + (last == null ? "작업 기록 없음" : last));
            return new Ticket(versionId, v.baseDate(), file);
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    /** 앱이 꺼져 끝나지 못한 실행(STARTED로 남음)을 실패로 표시한다. 그래야 같은 판으로 다시 시작할 수 있다. */
    private void recoverInterrupted(long versionId) {
        JobExecution last = jobRepository.getLastJobExecution(StdLoadJob.JOB_NAME, identifying(versionId));
        if (last != null && last.isRunning()) {
            jobOperator.recover(last);
            log.info("멈춘 표준코드 적재 실행을 실패로 정리 versionId={} executionId={}", versionId, last.getId());
        }
    }

    /** 작업을 가르는 값은 versionId 하나뿐이다. 파일 이름은 기록용(identifying=false). */
    private static JobParameters identifying(long versionId) {
        return new JobParametersBuilder().addLong("versionId", versionId).toJobParameters();
    }

    private Path uploadedFile(LocalDate baseDate) {
        return uploadDir.resolve("std_code_" + baseDate.format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv");
    }

    /**
     * 배경에서 {@link #run} 을 돌린다. 실행기가 일을 받지 못하면(RejectedExecutionException 등) run 의 finally 가
     * 돌지 않아 '적재 중' 잠금이 앱을 다시 켤 때까지 남으므로 여기서 푼다.
     */
    public void submit(java.util.concurrent.Executor executor, Ticket ticket, String actor) {
        try {
            executor.execute(() -> run(ticket, actor));
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    /** 적재 작업을 돌린다. prepare 가 끝난(커밋된) 뒤에 부른다. 트랜잭션 안에서 부르지 않는다. */
    public Result run(Ticket ticket, String actor) {
        long versionId = ticket.versionId();
        runningVersion.set(versionId);
        try {
            JobParameters params = new JobParametersBuilder()
                    .addLong("versionId", versionId)
                    .addString("file", ticket.file().getFileName().toString(), false)
                    .toJobParameters();
            JobExecution execution = jobOperator.start(jobs.create(versionId, ticket.file()), params);
            StepExecution step = execution.getStepExecutions().iterator().next();
            long written = step.getWriteCount();
            long skipped = step.getFilterCount();
            if (execution.getStatus() != BatchStatus.COMPLETED) {
                audit.recordFor(actor, "STD_LOAD_FAIL", "STD_VERSION", String.valueOf(versionId),
                        "기준일 " + ticket.baseDate() + ", 상태 " + execution.getStatus() + ", 넣은 행 " + written);
                return new Result(versionId, execution.getStatus().name(), written, skipped, false, null);
            }
            skipped = mapper.skippedTotal(execution.getId());
            mapper.finishVersion(versionId, skipped);
            // 비교(병원 영향 수)는 현재 판을 바꾸기 전에 한다. 현재 판이 바뀌면 자동 연결(MDC-010)이 연결을 새 판으로 다시 만든다.
            StdCompare compared = compareWithPrevious(versionId, actor);
            compareWithNext(versionId, actor);
            boolean madeCurrent = activateIfNewest(versionId, ticket.baseDate());
            audit.recordFor(actor, "STD_LOAD_DONE", "STD_VERSION", String.valueOf(versionId),
                    "기준일 " + ticket.baseDate() + ", 넣은 행 " + written + ", 건너뛴 행 " + skipped
                            + (madeCurrent ? ", 현재 판으로 바꿈" : ""));
            return new Result(versionId, BatchStatus.COMPLETED.name(), written, skipped, madeCurrent, compared);
        } catch (Exception e) {
            log.error("표준코드 적재 실패 versionId={}", versionId, e);
            audit.recordFor(actor, "STD_LOAD_FAIL", "STD_VERSION", String.valueOf(versionId),
                    "기준일 " + ticket.baseDate() + ", " + e.getClass().getSimpleName());
            return new Result(versionId, BatchStatus.FAILED.name(), 0, 0, false, null);
        } finally {
            runningVersion.set(0);
            running.set(false);
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    /**
     * 판 목록. 지금 이 앱이 적재 중인 판은 '적재 중'으로, 기록에는 '적재 중'인데 실제로 돌지 않는 판
     * (앱이 적재 도중 꺼진 경우)은 '중단됨'으로 보여 준다. 그래야 [올리고 적재]가 영영 막히지 않고 [다시 실행]을 고를 수 있다.
     */
    public List<StdVersionView> versions() {
        long busy = runningVersion.get();
        return mapper.listVersions().stream()
                .map(v -> v.versionId() == busy ? v.withJobStatus("STARTED")
                        : v.loading() ? v.withJobStatus(StdVersionView.INTERRUPTED) : v)
                .toList();
    }

    /** 그 판의 적재 작업을 지금 이 앱이 돌리고 있는지 */
    public boolean isLoading(long versionId) {
        return runningVersion.get() == versionId;
    }

    /** 관리자가 고른 판을 현재 판으로(STD-004). 적재가 끝난 판만 고를 수 있다. */
    @Transactional
    public StdVersion makeCurrent(long versionId) {
        StdVersion v = mapper.findVersion(versionId)
                .orElseThrow(() -> new StdLoadException(HttpStatus.NOT_FOUND, "그런 판이 없습니다."));
        if (!"COMPLETED".equals(mapper.lastJobStatus(versionId).orElse(null))) {
            throw new StdLoadException(HttpStatus.CONFLICT, "적재가 끝나지 않은 판은 현재 판으로 고를 수 없습니다.");
        }
        mapper.makeCurrent(versionId);
        audit.record("STD_SET_CURRENT", "STD_VERSION", String.valueOf(versionId), "기준일 " + v.baseDate());
        events.publishEvent(new StdVersionActivatedEvent(versionId, v.baseDate()));
        return v;
    }

    /** 현재 판이 없거나 이번 판의 기준일이 더 늦으면 현재 판으로 바꾼다(MDC-003 ④). */
    private boolean activateIfNewest(long versionId, LocalDate baseDate) {
        Optional<StdVersion> current = mapper.findCurrent();
        if (current.isPresent() && !baseDate.isAfter(current.get().baseDate())) {
            return false;
        }
        mapper.makeCurrent(versionId);
        events.publishEvent(new StdVersionActivatedEvent(versionId, baseDate));
        return true;
    }

    /** 바로 앞 판과 비교 집계(MDC-004). 실패해도 적재는 끝난 것으로 둔다(화면에서 다시 비교할 수 있다). */
    private StdCompare compareWithPrevious(long versionId, String actor) {
        try {
            return compare.compareWithPrevious(versionId, actor).orElse(null);
        } catch (RuntimeException e) {
            log.warn("적재 뒤 자동 비교 실패 versionId={}", versionId, e);
            return null;
        }
    }

    /** 바로 뒤 판과도 비교(MDC-003 ⑤, 지난 판을 나중에 올린 때). 실패해도 적재는 끝난 것으로 둔다 */
    private void compareWithNext(long versionId, String actor) {
        try {
            compare.compareWithNext(versionId, actor);
        } catch (RuntimeException e) {
            log.warn("적재 뒤 뒤 판과 자동 비교 실패 versionId={}", versionId, e);
        }
    }

    private static List<String> checkHeader(Path file) throws IOException {
        try (BufferedReader r = Files.newBufferedReader(file, StdCsvLineReader.CP949)) {
            return StdCsvFormat.checkHeader(r.readLine());
        } catch (CharacterCodingException e) {
            return List.of("글자 형식이 cp949가 아닙니다. 심평원에서 받은 파일을 엑셀로 다시 저장하지 말고 그대로 올려 주세요.");
        }
    }

    private static List<String> checkCodes(Path file) throws IOException {
        // 머리글은 엄격히 봤으니, 본문은 적재처럼 깨진 글자를 대체 문자로 읽는다(한 글자 때문에 500 나지 않게)
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Files.newInputStream(file), StdCsvLineReader.CP949))) {
            return StdCsvFormat.checkCodes(r);
        }
    }

    private static String displayName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            return "(이름 없음)";
        }
        String n = originalName.replace('\\', '/');
        String name = n.substring(n.lastIndexOf('/') + 1);
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static String currentLogin() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a == null ? null : a.getName();
    }
}

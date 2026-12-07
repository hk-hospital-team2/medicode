package com.medicode.web;

import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.auth.CurrentUser;
import com.medicode.bid.BidService;
import com.medicode.common.BusinessException;
import com.medicode.job.JobService;
import com.medicode.maker.MakerService;
import com.medicode.mfds.MfdsService;
import com.medicode.sample.SampleDataService;
import com.medicode.stdcode.StdService;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.batch.core.job.Job;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 자료 메뉴: 공고 적재 · 제조사 변경 · 연도별 비교 · 심평원 코드 · 식약처 수집 · 감사 이력 · 설정. */
@Controller
public class DataController {

    private final BidService bids;
    private final MakerService maker;
    private final StdService std;
    private final MfdsService mfds;
    private final SampleDataService sample;
    private final AuditService audit;
    private final JobService jobs;
    private final CurrentUser currentUser;
    private final Job stdLoadJob;
    private final Job mfdsJob;
    private final Job sampleLoadJob;
    private final Path uploadDir;

    public DataController(BidService bids, MakerService maker, StdService std, MfdsService mfds, SampleDataService sample,
                          AuditService audit, JobService jobs, CurrentUser currentUser,
                          @Qualifier(JobService.STD_LOAD) Job stdLoadJob, @Qualifier(JobService.MFDS) Job mfdsJob,
                          @Qualifier(JobService.SAMPLE) Job sampleLoadJob, @Value("${medicode.upload-dir}") String uploadDir) {
        this.bids = bids;
        this.maker = maker;
        this.std = std;
        this.mfds = mfds;
        this.sample = sample;
        this.audit = audit;
        this.jobs = jobs;
        this.currentUser = currentUser;
        this.stdLoadJob = stdLoadJob;
        this.mfdsJob = mfdsJob;
        this.sampleLoadJob = sampleLoadJob;
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @GetMapping("/notices")
    public String notices(Model model) {
        model.addAttribute("page", "notices");
        model.addAttribute("notices", bids.notices());
        model.addAttribute("sampleDir", sample.dir().toString());
        model.addAttribute("sampleFiles", sample.files());
        model.addAttribute("sampleRunning", jobs.running(JobService.SAMPLE));
        model.addAttribute("jobs", jobs.recent(12));
        return "notices";
    }

    @PostMapping("/notices/upload")
    public String uploadNotice(@RequestParam MultipartFile file, @RequestParam(defaultValue = "") String postNo,
                               @RequestParam(defaultValue = "") String kind,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                               RedirectAttributes ra) {
        return ViewSupport.run(ra, "/notices", () -> {
            var user = currentUser.requireProcessor();
            String name = file.getOriginalFilename();
            BidService.NameInfo ni = BidService.parseName(name);
            String post = !postNo.isBlank() ? postNo : (ni == null ? "" : ni.postNo());
            String k = !kind.isBlank() ? kind : (ni == null ? "" : ni.kind());
            LocalDate d = date != null ? date : (ni == null ? null : ni.date());
            try (InputStream in = file.getInputStream()) {
                var n = bids.upload(in, name, post, k, d, user, true);
                return "공고 " + n.postNo + " 적재 (" + n.formType + " " + n.rowCount + "행) · 병합 후 재점검했습니다.";
            } catch (IOException e) {
                throw new BusinessException("파일을 읽지 못했습니다: " + e.getMessage());
            }
        });
    }

    @PostMapping("/admin/sample-load")
    public String sampleLoad(RedirectAttributes ra) {
        return ViewSupport.run(ra, "/notices", () -> {
            AppUser user = currentUser.requireAdmin();
            if (sample.files().isEmpty()) {
                throw new BusinessException("샘플 폴더에 파일이 없습니다: " + sample.dir());
            }
            requireIdle();
            jobs.runAsync(sampleLoadJob, Map.of("loginId", user.loginId));
            return "샘플 일괄 적재(Spring Batch)를 시작했습니다. 표준코드 2개 판 적재에 몇 분 걸립니다. 아래 실행 기록에서 진행을 확인하세요.";
        });
    }

    @PostMapping("/admin/jobs/{id}/restart")
    public String restart(@PathVariable long id, @RequestParam(defaultValue = "/settings") String back, RedirectAttributes ra) {
        return ViewSupport.run(ra, back.startsWith("/") ? back : "/settings", () -> {
            currentUser.requireAdmin();
            requireIdle();
            return "재실행 완료: " + jobs.restart(id);
        });
    }

    /** 표준코드·샘플 적재는 같은 테이블을 지우고 다시 넣으므로 동시에 하나만 돌린다 (중복 클릭 방지). */
    private void requireIdle() {
        if (jobs.running(JobService.STD_LOAD) || jobs.running(JobService.SAMPLE)) {
            throw new BusinessException("다른 적재 작업이 실행 중입니다. 끝난 뒤 다시 시도하세요 (설정 → 자동 작업 실행 기록).");
        }
    }

    @GetMapping("/maker")
    public String maker(Model model) {
        var list = maker.list();
        model.addAttribute("page", "maker");
        model.addAttribute("list", list);
        model.addAttribute("beforeOk", list.stream().filter(m -> m.beforeInList).count());
        model.addAttribute("afterOk", list.stream().filter(m -> m.afterInCand).count());
        return "maker";
    }

    @PostMapping("/maker/upload")
    public String uploadMaker(@RequestParam MultipartFile file, RedirectAttributes ra) {
        return ViewSupport.run(ra, "/maker", () -> {
            var user = currentUser.requireProcessor();
            try (InputStream in = file.getInputStream()) {
                return "제조사 변경 " + maker.upload(in, file.getOriginalFilename(), user) + "건을 적재했습니다.";
            } catch (IOException e) {
                throw new BusinessException("파일을 읽지 못했습니다: " + e.getMessage());
            }
        });
    }

    @GetMapping("/year")
    public String year(Model model) {
        model.addAttribute("page", "year");
        model.addAttribute("diffs", bids.yearDiffs());
        return "year";
    }

    @GetMapping("/ref")
    public String ref(@RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute("page", "ref");
        model.addAttribute("versions", std.versions());
        model.addAttribute("compare", std.latestCompare());
        model.addAttribute("q", q);
        model.addAttribute("found", std.search(q));
        model.addAttribute("jobs", jobs.recent(8));
        return "ref";
    }

    /** 표준코드 적재: 업로드 파일을 보관 폴더에 저장한 뒤 Spring Batch 작업(stdLoadJob)으로 적재·비교·재점검한다. */
    @PostMapping("/admin/std-upload")
    public String uploadStd(@RequestParam MultipartFile file,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate baseDate,
                            RedirectAttributes ra) {
        return ViewSupport.run(ra, "/ref", () -> {
            AppUser user = currentUser.requireAdmin();
            requireIdle();
            String name = file.getOriginalFilename() == null ? "표준코드.csv" : file.getOriginalFilename();
            LocalDate d = baseDate != null ? baseDate : StdService.dateFromName(name);
            if (d == null) {
                throw new BusinessException("기준일을 알 수 없습니다. 파일 이름에 날짜(예: 20260831)가 있거나 기준일을 입력해야 합니다.");
            }
            Path saved;
            try {
                Files.createDirectories(uploadDir);
                saved = uploadDir.resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + "_std_" + d + ".csv");
                try (InputStream in = file.getInputStream()) {
                    Files.copy(in, saved, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                throw new BusinessException("파일을 저장하지 못했습니다: " + e.getMessage());
            }
            String msg = jobs.run(stdLoadJob, Map.of("filePath", saved.toString(), "fileName", name, "baseDate", d.toString(),
                "loginId", user.loginId, "autoRecheck", "true"));
            return "표준코드 적재 완료: " + msg;
        });
    }

    @GetMapping("/mfds")
    public String mfds(Model model) {
        model.addAttribute("page", "mfds");
        model.addAttribute("hasKey", mfds.props().hasKey());
        model.addAttribute("endpoints", mfds.props().getEndpoints());
        model.addAttribute("cron", mfds.props().getCron());
        model.addAttribute("notices", mfds.recent(200));
        model.addAttribute("total", mfds.count());
        model.addAttribute("last", jobs.last(JobService.MFDS));
        model.addAttribute("lastOk", jobs.lastSuccess(JobService.MFDS));
        return "mfds";
    }

    @PostMapping("/admin/mfds-run")
    public String mfdsRun(RedirectAttributes ra) {
        return ViewSupport.run(ra, "/mfds", () -> {
            AppUser user = currentUser.requireAdmin();
            if (jobs.running(JobService.MFDS)) {
                throw new BusinessException("식약처 수집이 이미 실행 중입니다.");
            }
            return "식약처 수집: " + jobs.run(mfdsJob, Map.of("loginId", user.loginId));
        });
    }

    @GetMapping("/audit")
    public String audit(Model model) {
        model.addAttribute("page", "audit");
        model.addAttribute("logs", audit.recent(500));
        return "audit";
    }

    @GetMapping("/settings")
    public String settings(Model model) {
        model.addAttribute("page", "settings");
        model.addAttribute("jobs", jobs.recent(20));
        return "settings";
    }
}

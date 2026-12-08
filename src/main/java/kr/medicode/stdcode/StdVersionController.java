package kr.medicode.stdcode;

import java.io.IOException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 표준코드 판 관리 화면과 API(MDC-003, SCR-03, STD-001~004). 관리자만 쓴다.
 * 적재는 배경에서 돌고, 화면은 판 목록의 작업 상태로 진행을 보여 준다.
 */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class StdVersionController {

    private final StdLoadService service;
    private final StdCompareService compareService;
    private final TaskExecutor executor;

    public StdVersionController(StdLoadService service, StdCompareService compareService,
                                @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.service = service;
        this.compareService = compareService;
        this.executor = executor;
    }

    /** 비교 요청 본문(STD-005). */
    public record CompareRequest(@NotNull Long fromId, @NotNull Long toId) {
    }

    @GetMapping("/std/versions")
    public String page(@RequestParam(required = false) Long affected, Model model) {
        List<StdVersionView> versions = service.versions();
        List<StdVersionView> done = versions.stream().filter(v -> "COMPLETED".equals(v.jobStatus())).toList();
        model.addAttribute("versions", versions);
        model.addAttribute("comparable", done);
        model.addAttribute("compares", compareService.list());
        model.addAttribute("yearSteps", compareService.yearSteps(versions));
        // 비교 표의 "병원 영향 품목" 숫자를 누르면 그 품목 목록을 아래에 보여 준다(12-07 U-07)
        if (affected != null) {
            compareService.affected(affected).ifPresent(x -> model.addAttribute("affected", x));
        }
        model.addAttribute("loading", service.isRunning() || versions.stream().anyMatch(StdVersionView::loading));
        return "stdcode/versions";
    }

    /** SCR-03 두 판 비교(MDC-004). 기준일이 이른 판을 이전 판으로 놓는다. */
    @PostMapping("/std/versions/compare")
    public String compare(@RequestParam long fromId, @RequestParam long toId, RedirectAttributes ra) {
        try {
            StdCompare c = compareService.compare(fromId, toId, null);
            ra.addFlashAttribute("info", c.fromBaseDate() + " → " + c.toBaseDate() + " 비교를 마쳤습니다. 바뀐 코드 "
                    + String.format("%,d", c.changedTotal()) + "개(" + c.changedRatio() + "%).");
            ra.addFlashAttribute("highlight", c.compareId());
        } catch (StdLoadException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/std/versions#compare";
    }

    /** STD-005 두 판 비교: 200 집계 / 400 같은 판 / 404 없는 판 / 409 적재 안 끝남 */
    @PostMapping("/api/std/compare")
    @ResponseBody
    public ResponseEntity<Object> compareApi(@Valid @RequestBody CompareRequest req) {
        try {
            return ResponseEntity.ok(compareService.compare(req.fromId(), req.toId(), null));
        } catch (StdLoadException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    /** 지금까지 비교한 결과 목록 */
    @GetMapping("/api/std/compare")
    @ResponseBody
    public List<StdCompare> compares() {
        return compareService.list();
    }

    @PostMapping("/std/versions")
    public String upload(@RequestParam("file") MultipartFile file,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate baseDate,
                         Authentication auth, RedirectAttributes ra) throws IOException {
        try {
            StdLoadService.Ticket t = start(file, baseDate, auth);
            ra.addFlashAttribute("info", "기준일 " + t.baseDate() + " 판 적재를 시작했습니다. 31만 행이면 몇 분 걸립니다. "
                    + "이 화면을 새로 고치면 상태가 바뀝니다.");
        } catch (StdLoadException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("reasons", e.reasons());
        }
        return "redirect:/std/versions";
    }

    @PostMapping("/std/versions/{id}/current")
    public String makeCurrent(@PathVariable long id, RedirectAttributes ra) {
        try {
            StdVersion v = service.makeCurrent(id);
            // 판이 바뀌면 자동 연결·재점검이 같은 요청 안에서(커밋 직후) 끝난다. 시연에서 "자동으로 돌았다"를 화면으로 보여 준다(12-07 리허설)
            ra.addFlashAttribute("info", "기준일 " + v.baseDate() + " 판을 현재 판으로 바꿨습니다. "
                    + "새 판으로 자동 연결과 재점검도 끝났습니다. 결과는 대시보드와 점검 결과(최근 점검)에서 볼 수 있습니다.");
        } catch (StdLoadException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/std/versions";
    }

    /**
     * [다시 실행](HIST-004): 실패·중단된 적재를 이어서 돌린다. 판 관리 화면과 이력 화면의 작업 기록에서 부른다.
     * from=history 이면 이력 화면으로 돌아간다.
     */
    @PostMapping("/std/versions/{id}/rerun")
    public String rerun(@PathVariable long id, @RequestParam(required = false) String from, Authentication auth,
                        RedirectAttributes ra) {
        try {
            StdLoadService.Ticket t = startRerun(id, auth);
            ra.addFlashAttribute("info", "기준일 " + t.baseDate() + " 판 적재를 다시 시작했습니다. 실패한 곳 다음 줄부터 이어서 넣습니다. "
                    + "화면을 새로 고치면 상태가 바뀝니다.");
        } catch (StdLoadException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "history".equals(from) ? "redirect:/history#jobs" : "redirect:/std/versions";
    }

    /** HIST-004 적재 다시 실행: 202 {versionId} / 404 없는 판 / 409 이미 끝남·다른 적재 중·파일 없음 */
    @PostMapping("/api/std/versions/{id}/rerun")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> rerunApi(@PathVariable long id, Authentication auth) {
        try {
            StdLoadService.Ticket t = startRerun(id, auth);
            return ResponseEntity.accepted().body(Map.of("versionId", t.versionId(), "baseDate", t.baseDate().toString()));
        } catch (StdLoadException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    private StdLoadService.Ticket startRerun(long id, Authentication auth) {
        StdLoadService.Ticket ticket = service.prepareRerun(id);
        String actor = auth.getName();
        executor.execute(() -> service.run(ticket, actor));
        return ticket;
    }

    /** STD-003 판 목록 */
    @GetMapping("/api/std/versions")
    @ResponseBody
    public List<StdVersionView> versions() {
        return service.versions();
    }

    /** STD-002 적재 시작: 202 {versionId} / 400 형식 다름 / 409 같은 기준일·적재 중 */
    @PostMapping("/api/std/versions")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> uploadApi(@RequestParam("file") MultipartFile file,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate baseDate,
            Authentication auth) throws IOException {
        try {
            StdLoadService.Ticket t = start(file, baseDate, auth);
            return ResponseEntity.accepted().body(Map.of("versionId", t.versionId(), "baseDate", t.baseDate().toString()));
        } catch (StdLoadException e) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("message", e.getMessage());
            body.put("reasons", e.reasons());
            return ResponseEntity.status(e.status()).body(body);
        }
    }

    /** STD-004 현재 판 바꾸기 */
    @PostMapping("/api/std/versions/{id}/current")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> makeCurrentApi(@PathVariable long id) {
        try {
            StdVersion v = service.makeCurrent(id);
            return ResponseEntity.ok(Map.of("versionId", v.versionId(), "baseDate", v.baseDate().toString()));
        } catch (StdLoadException e) {
            return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
        }
    }

    private StdLoadService.Ticket start(MultipartFile file, LocalDate baseDate, Authentication auth) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new StdLoadException(HttpStatus.BAD_REQUEST, "올릴 CSV 파일을 골라 주세요.");
        }
        StdLoadService.Ticket ticket = service.prepare(file.getInputStream(), file.getOriginalFilename(), baseDate);
        String actor = auth.getName();
        executor.execute(() -> service.run(ticket, actor));   // prepare 가 커밋된 뒤 배경에서 적재
        return ticket;
    }
}

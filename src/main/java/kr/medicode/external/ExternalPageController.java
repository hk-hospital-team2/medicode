package kr.medicode.external;

import java.io.IOException;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.medicode.external.MakerChangeViews.Row;

/**
 * 바깥 변경 확인(SCR-09, EXT-001). 탭: 제조사 변경(MDC-021) | 식약처(MDC-027).
 * 안내 파일 올리기·다시 판정은 담당자·관리자, 보기는 모두.
 */
@Controller
public class ExternalPageController {

    private final MakerChangeService makers;
    private final MfdsService mfds;
    private final MfdsHttpSource mfdsSource;

    public ExternalPageController(MakerChangeService makers, MfdsService mfds, MfdsHttpSource mfdsSource) {
        this.makers = makers;
        this.mfds = mfds;
        this.mfdsSource = mfdsSource;
    }

    @GetMapping("/external")
    public String view(@RequestParam(defaultValue = "maker") String tab, @RequestParam(required = false) String file,
                       @RequestParam(required = false) String state, Model model) {
        String t = "mfds".equals(tab) ? "mfds" : "maker";
        model.addAttribute("tab", t);
        if ("maker".equals(t)) {
            List<String> files = makers.files();
            String f = file != null && files.contains(file) ? file : null;
            List<Row> all = makers.list(f);
            model.addAttribute("files", files);
            model.addAttribute("file", f);
            model.addAttribute("summary", MakerChangeViews.Summary.of(all));
            String st = state != null && List.of("TODO", "PENDING", "APPLIED", "NOT_IN_LIST").contains(state) ? state : null;
            model.addAttribute("state", st);
            model.addAttribute("rows", st == null ? all : all.stream().filter(r -> r.state().equals(st)).toList());
        }
        if ("mfds".equals(t)) {
            model.addAttribute("status", mfds.status(mfdsSource.keyConfigured()));
            model.addAttribute("notices", mfds.recent());
        }
        return "external/index";
    }

    @PostMapping("/external/maker-changes")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String upload(@RequestParam(value = "file", required = false) MultipartFile file, RedirectAttributes ra)
            throws IOException {
        if (file == null || file.isEmpty()) {
            ra.addFlashAttribute("error", "올릴 안내 파일(xlsx)을 고르세요.");
            return "redirect:/external";
        }
        try {
            MakerChangeViews.UploadResult r = makers.upload(file.getInputStream(), file.getOriginalFilename());
            ra.addFlashAttribute("uploaded", r);
            ra.addAttribute("file", r.sourceFile());
        } catch (MakerChangeException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("problems", e.problems());
        }
        return "redirect:/external";
    }

    @PostMapping("/external/maker-changes/judge")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String rejudge(RedirectAttributes ra) {
        ra.addFlashAttribute("judged", makers.rejudge());
        return "redirect:/external";
    }

    @PostMapping("/external/mfds/collect")
    @PreAuthorize("hasRole('ADMIN')")
    public String collectMfds(RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("collected", mfds.collect());
        } catch (MfdsException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        ra.addAttribute("tab", "mfds");
        return "redirect:/external";
    }

    /** 키 없이도 쓸 수 있다: 이미 저장된 보고를 지금 원내 품목·연결과 다시 맞춰 본다(시연 데이터 확인용) */
    @PostMapping("/external/mfds/recheck")
    @PreAuthorize("hasRole('ADMIN')")
    public String recheckMfds(RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("collected", mfds.recheck(0, 0, 0));
        } catch (MfdsException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        ra.addAttribute("tab", "mfds");
        return "redirect:/external";
    }
}

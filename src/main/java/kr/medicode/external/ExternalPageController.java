package kr.medicode.external;

import java.io.IOException;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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

    /** 식약처 탭 목록에 한 번에 보이는 최대 건수(나머지는 점검 결과 화면 EXT 탭에서) */
    static final int MFDS_ROWS = 300;

    /** 마지막 성공 수집에서 새로 생긴 공지를 몇 건까지 보일지 */
    static final int NEW_NOTICES = 20;

    private final MakerChangeService makers;
    private final MfdsService mfds;

    public ExternalPageController(MakerChangeService makers, MfdsService mfds) {
        this.makers = makers;
        this.mfds = mfds;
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
        } else {
            String rule = state != null && MfdsMatcher.RULES.contains(state) ? state : null;
            model.addAttribute("rule", rule);
            model.addAttribute("status", mfds.status());
            List<MfdsViews.FetchStep> steps = mfds.recentSteps();
            MfdsViews.FetchStep latest = steps.stream().filter(s -> s.fetch().success()).findFirst().orElse(null);
            model.addAttribute("fetches", steps);
            model.addAttribute("latest", latest);
            model.addAttribute("newNotices", latest == null ? List.of() : mfds.newNotices(latest.fetch().fetchId(), NEW_NOTICES));
            model.addAttribute("maxNew", NEW_NOTICES);
            model.addAttribute("hits", mfds.hits(rule, MFDS_ROWS));
            model.addAttribute("maxRows", MFDS_ROWS);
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

    /** [지금 수집](관리자, EXT-004와 같음). 끝날 때까지 기다린 뒤 결과나 실패 까닭을 보여 준다 */
    @PostMapping("/external/mfds/collect")
    @PreAuthorize("hasRole('ADMIN')")
    public String collect(Authentication auth, RedirectAttributes ra) {
        ra.addAttribute("tab", "mfds");
        if (!mfds.enabled()) {
            ra.addFlashAttribute("error", "공공데이터포털 인증 키(PUBLIC_API_KEY)가 없어 식약처 수집이 꺼져 있습니다.");
            return "redirect:/external";
        }
        try {
            ra.addFlashAttribute("collected", mfds.collect("MANUAL", auth.getName()));
        } catch (MfdsException e) {
            ra.addFlashAttribute("error", "수집 실패: " + e.getMessage());
        }
        return "redirect:/external";
    }

    /** [다시 대조](담당자·관리자): 저장된 공지로만 원내 품목과 다시 맞춘다 */
    @PostMapping("/external/mfds/match")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public String rematch(RedirectAttributes ra) {
        ra.addAttribute("tab", "mfds");
        try {
            ra.addFlashAttribute("matched", mfds.rematch());
        } catch (MfdsException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/external";
    }
}

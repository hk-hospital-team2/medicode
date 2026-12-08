package kr.medicode.item;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.medicode.common.Concurrency;

/** 입찰 공고 관리 화면(SCR-05, BID-001): 내역서 올리기, 공고 목록, 원내코드 기준 병합. 담당자·관리자. */
@Controller
@PreAuthorize("hasAnyRole('STAFF','ADMIN')")
public class BidPageController {

    private final BidUploadService upload;
    private final BidMergeService merge;

    public BidPageController(BidUploadService upload, BidMergeService merge) {
        this.upload = upload;
        this.merge = merge;
    }

    @GetMapping("/bids")
    public String page(@RequestParam(required = false) Integer year, Model model) {
        List<Integer> years = upload.years();
        Integer y = year != null ? year : years.isEmpty() ? null : years.get(0);
        model.addAttribute("years", years);
        model.addAttribute("year", y);
        model.addAttribute("notices", y == null ? List.of() : upload.notices(y));
        model.addAttribute("itemCount", merge.itemCount());
        return "item/bids";
    }

    @PostMapping("/bids")
    public String upload(@RequestParam("file") MultipartFile file, @RequestParam(required = false) String noticeNo,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate postedDate,
                         @RequestParam(required = false) String kind, RedirectAttributes ra) throws IOException {
        try {
            if (file == null || file.isEmpty()) {
                throw new BidException(org.springframework.http.HttpStatus.BAD_REQUEST, "올릴 파일(xlsx 또는 csv)을 골라 주세요.");
            }
            BidUploadResult r = upload.upload(file.getInputStream(), file.getOriginalFilename(), noticeNo, postedDate, kind);
            ra.addFlashAttribute("uploaded", r);
            ra.addAttribute("year", r.postedDate().getYear());
        } catch (BidException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("reasons", e.reasons());
            // 파일은 브라우저가 다시 고르게 하지만, 적은 글 번호·게시일·종류는 되살린다
            ra.addFlashAttribute("draftNoticeNo", noticeNo);
            ra.addFlashAttribute("draftPostedDate", postedDate);
            ra.addFlashAttribute("draftKind", kind);
        }
        return "redirect:/bids";
    }

    @PostMapping("/bids/merge")
    public String merge(@RequestParam int year, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("merged", Concurrency.retry(() -> merge.merge(year)));
        } catch (BidException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        ra.addAttribute("year", year);
        return "redirect:/bids";
    }
}

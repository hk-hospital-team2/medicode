package kr.medicode.item;

import java.io.IOException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import kr.medicode.common.Concurrency;

/** 입찰 공고 API(BID-002~004). 담당자·관리자. */
@RestController
@PreAuthorize("hasAnyRole('STAFF','ADMIN')")
public class BidController {

    private final BidUploadService upload;
    private final BidMergeService merge;
    private final YearCompareService years;

    public BidController(BidUploadService upload, BidMergeService merge, YearCompareService years) {
        this.upload = upload;
        this.merge = merge;
        this.years = years;
    }

    public record MergeRequest(@NotNull Integer year) {
    }

    /** BID-002 내역서 올리기: 201 결과 / 400 양식 다름·값 없음 / 409 같은 글 번호 */
    @PostMapping("/api/bids")
    public ResponseEntity<Object> upload(@RequestParam("file") MultipartFile file,
                                         @RequestParam(required = false) String noticeNo,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate postedDate,
                                         @RequestParam(required = false) String kind) throws IOException {
        try {
            if (file == null || file.isEmpty()) {
                throw new BidException(HttpStatus.BAD_REQUEST, "올릴 파일(xlsx 또는 csv)을 골라 주세요.");
            }
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(upload.upload(file.getInputStream(), file.getOriginalFilename(), noticeNo, postedDate, kind));
        } catch (BidException e) {
            return error(e);
        }
    }

    /** BID-003 공고 목록 */
    @GetMapping("/api/bids")
    public List<BidNotice> list(@RequestParam(required = false) Integer year) {
        return upload.notices(year);
    }

    /** BID-004 공고 병합: 200 결과 / 400 그 해 공고 없음 */
    @PostMapping("/api/bids/merge")
    public ResponseEntity<Object> merge(@Valid @RequestBody MergeRequest req) {
        try {
            return ResponseEntity.ok(Concurrency.retry(() -> merge.merge(req.year())));
        } catch (BidException e) {
            return error(e);
        }
    }

    /**
     * BID-005 연도별 비교(MDC-009): 200 이어짐·빠짐·신규 수와 목록 / 400 같은 해 / 404 그해 정기 공고 없음.
     * 비우면 정기 공고가 있는 가장 늦은 두 해를 비교한다.
     */
    @GetMapping("/api/bids/year-diff")
    public ResponseEntity<Object> yearDiff(@RequestParam(required = false) Integer from,
                                           @RequestParam(required = false) Integer to) {
        try {
            int[] pair = YearComparePage.pick(years.years(), from, to);
            YearDiff d = years.compare(pair[0], pair[1]);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("counts", d.counts());
            body.put("kept", d.kept());
            body.put("gone", d.gone());
            body.put("added", d.added());
            return ResponseEntity.ok(body);
        } catch (BidException e) {
            return error(e);
        }
    }

    private static ResponseEntity<Object> error(BidException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", e.getMessage());
        body.put("reasons", e.reasons());
        return ResponseEntity.status(e.status()).body(body);
    }
}

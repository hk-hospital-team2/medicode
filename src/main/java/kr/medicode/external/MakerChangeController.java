package kr.medicode.external;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import kr.medicode.external.MakerChangeViews.Row;

/** 제조사 변경 API(EXT-002 올리기, EXT-003 판정 목록). 올리기는 담당자·관리자, 보기는 모두. */
@RestController
public class MakerChangeController {

    private final MakerChangeService service;

    public MakerChangeController(MakerChangeService service) {
        this.service = service;
    }

    /** EXT-002 multipart file(xlsx): 201 {sourceFile, total, inserted, alreadyIn, inHospitalList, inCandidates, both} / 400 */
    @PostMapping("/api/maker-changes")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public ResponseEntity<Object> upload(@RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.upload(file.getInputStream(), file.getOriginalFilename()));
    }

    /** EXT-003 판정 목록(file 로 한 파일만) */
    @GetMapping("/api/maker-changes")
    public List<Row> list(@RequestParam(required = false) String file) {
        return service.list(file);
    }
}

package kr.medicode.stdcode;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 표준코드 검색 화면과 조회 API(MDC-005, SCR-04, STD-006·007). 로그인한 사람 모두 쓴다.
 * 적재·판 관리(StdCodeController, A 담당)와 파일을 나눠 두었다.
 */
@Controller
public class StdSearchController {

    private final StdSearchService service;

    public StdSearchController(StdSearchService service) {
        this.service = service;
    }

    /** 화면: 왼쪽 메뉴 · 가운데 목록 · 오른쪽 상세(id 를 고르면 채움). */
    @GetMapping("/std/search")
    public String page(@RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) Long id, Model model) {
        model.addAttribute("result", service.search(q, page));
        if (id != null) {
            service.detail(id).ifPresent(d -> model.addAttribute("detail", d));
        }
        return "stdcode/search";
    }

    /** JSON 목록(100건씩). */
    @GetMapping("/api/std/search")
    @ResponseBody
    public StdSearchPage search(@RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page) {
        return service.search(q, page);
    }

    @GetMapping("/api/std/codes/{id}")
    @ResponseBody
    public ResponseEntity<StdCodeDetail> detail(@PathVariable long id) {
        return ResponseEntity.of(service.detail(id));
    }
}

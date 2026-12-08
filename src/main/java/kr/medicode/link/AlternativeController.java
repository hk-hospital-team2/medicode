package kr.medicode.link;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** 공급중단 품목의 대체 후보 화면. 점검 결과 EXT-001·대시보드 식약처 표에서 연다. 로그인한 사람 모두 본다(보기만) */
@Controller
public class AlternativeController {

    private final AlternativeService service;

    public AlternativeController(AlternativeService service) {
        this.service = service;
    }

    @GetMapping("/links/alternatives")
    public String page(@RequestParam long item, Model model) {
        model.addAttribute("r", service.of(item)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "품목이 없습니다.")));
        return "link/alternatives";
    }
}

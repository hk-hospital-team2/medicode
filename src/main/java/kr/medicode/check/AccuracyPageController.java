package kr.medicode.check;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.http.ResponseEntity;

/** 점검 정확도 측정(MDC-025) 화면과 API. 열 때마다 메모리에서 다시 잰다(DB에 쓰지 않음) */
@Controller
public class AccuracyPageController {

    private final AccuracyService service;

    public AccuracyPageController(AccuracyService service) {
        this.service = service;
    }

    @GetMapping("/checks/accuracy")
    public String page(Model model) {
        service.measure().ifPresent(r -> model.addAttribute("report", r));
        return "check/accuracy";
    }

    @GetMapping("/api/checks/accuracy")
    @ResponseBody
    public ResponseEntity<AccuracyService.Report> api() {
        return service.measure().map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }
}

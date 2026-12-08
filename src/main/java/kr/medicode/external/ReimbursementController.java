package kr.medicode.external;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import kr.medicode.item.ItemViews;

/**
 * 급여 여부 조회(MDC-026). API(ITEM-005)는 JSON, 화면은 품목 상세의 [급여 여부 조회] → 같은 상세로 돌아가 결과를 보여 준다.
 * 품목 하나만 조회한다(목록 전체를 한 번에 부르지 않음).
 */
@Controller
public class ReimbursementController {

    private final ReimbursementService service;

    public ReimbursementController(ReimbursementService service) {
        this.service = service;
    }

    @GetMapping("/api/items/{id}/reimbursement")
    @ResponseBody
    public ResponseEntity<ReimbursementService.Result> api(@PathVariable long id) {
        return ResponseEntity.of(service.lookup(id));
    }

    @GetMapping("/items/{id}/reimbursement")
    public String page(@PathVariable long id, @RequestParam(required = false) String ret, RedirectAttributes ra) {
        var r = service.lookup(id);
        if (r.isEmpty()) {
            return "redirect:/items";
        }
        ra.addFlashAttribute("pay", r.get());
        String back = ItemViews.ItemFilter.back(ret);   // 보던 거르기·쪽 그대로
        if (back != null) {
            return "redirect:" + back;
        }
        return "redirect:" + UriComponentsBuilder.fromPath("/items").queryParam("q", r.get().hospCode())
                .queryParam("id", id).queryParam("tab", "basic").encode().build().toUriString();
    }
}

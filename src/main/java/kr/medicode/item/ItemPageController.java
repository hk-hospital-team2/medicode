package kr.medicode.item;

import java.util.Set;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import kr.medicode.link.CandidateService;
import kr.medicode.link.LinkMethod;

/**
 * 품목 마스터 화면(ITEM-001, SCR-06, MDC-008). 가운데 목록(100건씩) · 오른쪽 상세(id 를 고르면 채움).
 * 상세 탭: 기본(병원 ↔ 심평원) | 연결 | 점검 | 이력. 로그인한 사람 모두 본다.
 */
@Controller
public class ItemPageController {

    static final Set<String> TABS = Set.of("basic", "link", "check", "history");

    private final ItemService service;
    private final CandidateService candidates;

    public ItemPageController(ItemService service, CandidateService candidates) {
        this.service = service;
        this.candidates = candidates;
    }

    @GetMapping("/items")
    public String list(@RequestParam(required = false) String q, @RequestParam(required = false) String check,
                       @RequestParam(required = false) String linkMethod, @RequestParam(required = false) String bidGroup,
                       @RequestParam(required = false) Boolean exitPrevent, @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) Long id, @RequestParam(defaultValue = "basic") String tab,
                       @RequestParam(required = false) String newCode, @RequestParam(required = false) Long from,
                       @RequestParam(required = false) String reason, @RequestParam(required = false) String back,
                       Model model) {
        ItemViews.ItemFilter f = ItemService.filter(q, check, linkMethod, bidGroup, exitPrevent);
        model.addAttribute("result", service.list(f, page));
        model.addAttribute("methods", LinkMethod.ORDER);
        model.addAttribute("tab", TABS.contains(tab) ? tab : "basic");
        if (id != null) {
            service.detail(id).ifPresent(d -> model.addAttribute("detail", d));
            // 연결 없음 품목이면 연결 탭에 후보(MDC-011)를 보여 준다
            if ("link".equals(tab)) {
                candidates.of(id).ifPresent(u -> model.addAttribute("candidates", u));
            }
        }
        // 점검 결과(CHK-004 후속 코드 등)에서 [연결 변경 제안]으로 들어오면 제안 폼에 미리 채운다(MDC-012)
        model.addAttribute("newCode", newCode != null && newCode.matches("[0-9 -]{1,20}") ? newCode : null);
        model.addAttribute("from", from);
        // 점검 결과에서 왔으면 제안을 낸 뒤 그 규칙 목록으로 돌아가는 링크를 보여 준다(규칙 번호 모양만 받음)
        model.addAttribute("back", back != null && back.matches("(CHK|EXT)-\\d{3}") ? back : null);
        // 제조사 변경 안내(MDC-021)·후보(MDC-011)·점검 결과에서 들어오면 근거 첫 줄을 채워 둔다. 담당자가 고칠 수 있다
        model.addAttribute("reasonHint", reason != null && !reason.isBlank() && reason.length() <= 500 ? reason.strip() : null);
        return "item/items";
    }
}

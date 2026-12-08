package kr.medicode.item;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 품목 마스터 조회 API(ITEM-002 목록, ITEM-003 상세, MDC-008). 로그인한 사람 모두 쓴다. */
@RestController
public class ItemController {

    private final ItemService service;

    public ItemController(ItemService service) {
        this.service = service;
    }

    /** ITEM-002 목록(100건씩). check: 규칙 번호·ANY·NONE, linkMethod: 연결 방식·UNLINKED */
    @GetMapping("/api/items")
    public ItemViews.ItemPage list(@RequestParam(required = false) String q, @RequestParam(required = false) String check,
                                   @RequestParam(required = false) String linkMethod,
                                   @RequestParam(required = false) String bidGroup,
                                   @RequestParam(required = false) Boolean exitPrevent,
                                   @RequestParam(defaultValue = "1") int page) {
        return service.list(ItemService.filter(q, check, linkMethod, bidGroup, exitPrevent), page);
    }

    /** ITEM-003 상세: 병원 정보·심평원 정보·현재·이전 연결·검토 대상·제안·공고 이력. 없으면 404 */
    @GetMapping("/api/items/{id}")
    public ResponseEntity<ItemViews.ItemDetail> detail(@PathVariable long id) {
        return ResponseEntity.of(service.detail(id));
    }
}

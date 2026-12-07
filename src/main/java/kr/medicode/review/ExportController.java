package kr.medicode.review;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import kr.medicode.audit.AuditService;
import kr.medicode.check.CheckService;
import kr.medicode.check.CheckViews;
import kr.medicode.item.ItemService;
import kr.medicode.item.ItemViews;

/** CSV 내보내기(MDC-023, FN-23): 품목 마스터·점검 결과를 화면과 같은 조건으로. 모든 역할이 받을 수 있고 감사 이력에 남긴다 */
@Controller
public class ExportController {

    private final ItemService items;
    private final CheckService checks;
    private final AuditService audit;

    public ExportController(ItemService items, CheckService checks, AuditService audit) {
        this.items = items;
        this.checks = checks;
        this.audit = audit;
    }

    @GetMapping("/export/items.csv")
    public void items(@RequestParam(required = false) String q, @RequestParam(required = false) String check,
                      @RequestParam(required = false) String linkMethod, @RequestParam(required = false) String bidGroup,
                      @RequestParam(required = false) Boolean exitPrevent, HttpServletResponse res) throws IOException {
        ItemViews.ItemFilter f = ItemService.filter(q, check, linkMethod, bidGroup, exitPrevent);
        var rows = items.all(f);
        audit.record("CSV_EXPORT", "ITEM", null, "품목 마스터 " + rows.size() + "행 · 조건 " + f);
        try (CSVPrinter p = CsvExport.open(res, "품목마스터")) {
            p.printRecord("원내코드", "현재 보험코드", "공고 보험코드", "성분명", "규격", "입찰그룹", "퇴장방지", "연결 방식",
                    "공식 제품명", "검토 대상 규칙", "우선 검토", "시연용 데이터");
            for (ItemViews.ItemRow r : rows) {
                p.printRecord(CsvExport.code(r.hospCode()), CsvExport.code(r.insCode()), CsvExport.code(r.hospInsCode()),
                        CsvExport.text(r.ingredient()), CsvExport.text(r.spec()), CsvExport.text(r.bidGroup()),
                        r.exitPrevent() ? "Y" : "", r.linkLabel(), CsvExport.text(r.productName()),
                        r.checks() == null ? "" : r.checks(), r.urgent() ? "Y" : "", r.demo() ? "Y" : "");
            }
        }
    }

    @GetMapping("/export/checks.csv")
    public void checks(@RequestParam String rule, @RequestParam(defaultValue = "false") boolean all,
                       @RequestParam(required = false) String status, @RequestParam(defaultValue = "false") boolean urgent,
                       HttpServletResponse res) throws IOException {
        var rows = checks.results(rule, all, status, urgent);
        audit.record("CSV_EXPORT", "CHECK_RULE", rule, "점검 결과 " + rows.size() + "행");
        try (CSVPrinter p = CsvExport.open(res, "점검결과_" + rule)) {
            p.printRecord("규칙", "원내코드", "성분명", "규격", "입찰그룹", "그룹", "원인 값", "우선순위", "이번 점검", "처리 상태",
                    "처리 메모", "처리자", "처리 시각", "기준 판", "시연용 데이터");
            for (CheckViews.ResultItem i : rows) {
                CheckViews.ResultRow r = i.row();
                p.printRecord(r.ruleId(), CsvExport.code(r.hospCode()), CsvExport.text(r.ingredient()), CsvExport.text(r.spec()),
                        CsvExport.text(r.bidGroup()), CsvExport.code(r.groupKey()), CsvExport.code(r.causeValue()),
                        r.flagLabel(), r.stateLabel(), r.statusLabel(), CsvExport.text(r.note()), CsvExport.text(r.handledByName()),
                        r.handledAt(), r.baseDate(), r.demo() ? "Y" : "");
            }
        }
    }
}

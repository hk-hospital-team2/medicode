package kr.medicode.review;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.csv.CSVPrinter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import kr.medicode.audit.AuditService;
import kr.medicode.check.CheckService;
import kr.medicode.check.CheckViews;
import kr.medicode.item.ItemService;
import kr.medicode.stdcode.StdSearchService;
import kr.medicode.item.ItemViews;

/** CSV 내보내기(MDC-023, FN-23): 품목 마스터·점검 결과를 화면과 같은 조건으로. 연결 변경 목록은 승인자·관리자만, 나머지는 모든 역할이 받을 수 있고 감사 이력에 남긴다 */
@Controller
public class ExportController {

    private final ItemService items;
    private final CheckService checks;
    private final ProposalService proposals;
    private final AuditService audit;
    private final StdSearchService std;

    public ExportController(ItemService items, CheckService checks, ProposalService proposals, AuditService audit,
                            StdSearchService std) {
        this.items = items;
        this.checks = checks;
        this.proposals = proposals;
        this.audit = audit;
        this.std = std;
    }

    @GetMapping("/export/items.csv")
    public void items(@RequestParam(required = false) String q, @RequestParam(required = false) String check,
                      @RequestParam(required = false) String linkMethod, @RequestParam(required = false) String bidGroup,
                      @RequestParam(required = false) Boolean exitPrevent, HttpServletResponse res) throws IOException {
        ItemViews.ItemFilter f = ItemService.filter(q, check, linkMethod, bidGroup, exitPrevent);
        var rows = items.all(f);
        String baseDate = std.currentVersion().map(v -> v.baseDate().toString()).orElse("");   // MDC-029
        audit.record("CSV_EXPORT", "ITEM", null, "품목 마스터 " + rows.size() + "행 · 조건 " + f);
        try (CSVPrinter p = CsvExport.open(res, "품목마스터")) {
            p.printRecord("원내코드", "현재 보험코드", "공고 보험코드", "성분명", "규격", "입찰그룹", "퇴장방지", "연결 방식",
                    "공식 제품명", "검토 대상 규칙", "우선 검토", "기준 판", "시연용 데이터");
            for (ItemViews.ItemRow r : rows) {
                p.printRecord(CsvExport.code(r.hospCode()), CsvExport.code(r.insCode()), CsvExport.code(r.hospInsCode()),
                        CsvExport.text(r.ingredient()), CsvExport.text(r.spec()), CsvExport.text(r.bidGroup()),
                        r.exitPrevent() ? "Y" : "", r.linkLabel(), CsvExport.text(r.productName()),
                        r.checks() == null ? "" : r.checks(), r.urgent() ? "Y" : "", baseDate, r.demo() ? "Y" : "");
            }
        }
    }

    /**
     * 연결 변경 목록(MDC-023, 승인함 탭과 같은 조건). 기본은 승인된 변경: 병원 시스템에 옮겨 적을 "이전 코드 → 새 코드" 목록.
     * 기준 판은 승인할 때 확인한 표준코드 판의 기준일(MDC-029).
     */
    @GetMapping("/export/changes.csv")
    @PreAuthorize("hasAnyRole('APPROVER','ADMIN')")   // 승인함과 같은 권한: 다른 사람의 제안·반려 사유가 들어 있다
    public void changes(@RequestParam(defaultValue = "APPROVED") String status, HttpServletResponse res) throws IOException {
        var rows = proposals.exportRows("ALL".equals(status) ? null : status);
        audit.record("CSV_EXPORT", "LINK_PROPOSAL", null, "연결 변경 " + rows.size() + "행 · 상태 " + status);
        try (CSVPrinter p = CsvExport.open(res, "연결변경_" + status)) {
            p.printRecord("제안 번호", "상태", "원내코드", "성분명", "규격", "이전 보험코드", "새 보험코드", "근거", "출발 규칙",
                    "제안자", "제안 시각", "결재자", "결재 시각", "반려 사유", "승인 기준 판", "시연용 데이터");
            for (ProposalViews.ProposalRow r : rows) {
                p.printRecord(r.proposalId(), r.statusLabel(), CsvExport.code(r.hospCode()), CsvExport.text(r.ingredient()),
                        CsvExport.text(r.spec()), CsvExport.code(r.oldInsCode()), CsvExport.code(r.newInsCode()),
                        CsvExport.text(r.reason()), r.sourceRuleId() == null ? "" : r.sourceRuleId(),
                        CsvExport.text(r.proposedByName()), CsvExport.time(r.proposedAt()), CsvExport.text(r.decidedByName()), CsvExport.time(r.decidedAt()),
                        CsvExport.text(r.rejectReason()), r.precheckBaseDate() == null ? "" : r.precheckBaseDate(),
                        r.demo() ? "Y" : "");
            }
        }
    }

    @GetMapping("/export/checks.csv")
    public void checks(@RequestParam String rule, @RequestParam(defaultValue = "false") boolean all,
                       @RequestParam(required = false) String status, @RequestParam(defaultValue = "false") boolean urgent,
                       @RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean oldest,
                       HttpServletResponse res) throws IOException {
        // 화면과 같이, 그룹으로 묶는 규칙(CHK-005)은 같은 그룹이 붙어 있어야 해서 '오래 걸린 순'을 쓰지 않는다
        boolean grouped = checks.tabs().stream().anyMatch(t -> t.ruleId().equals(rule) && t.countByGroup());
        var rows = checks.results(rule, all, status, urgent, oldest && !grouped, q);
        audit.record("CSV_EXPORT", "CHECK_RULE", rule, "점검 결과 " + rows.size() + "행");
        try (CSVPrinter p = CsvExport.open(res, "점검결과_" + rule)) {
            p.printRecord("규칙", "원내코드", "성분명", "규격", "입찰그룹", "그룹", "원인 값", "우선순위", "이번 점검", "처리 상태",
                    "처리 메모", "처리자", "처리 시각", "기준 판", "후속 코드", "시연용 데이터");
            for (CheckViews.ResultItem i : rows) {
                CheckViews.ResultRow r = i.row();
                p.printRecord(r.ruleId(), CsvExport.code(r.hospCode()), CsvExport.text(r.ingredient()), CsvExport.text(r.spec()),
                        CsvExport.text(r.bidGroup()), CsvExport.code(r.groupKey()), CsvExport.code(r.causeValue()),
                        r.flagLabel(), r.stateLabel(), r.statusLabel(), CsvExport.text(r.note()), CsvExport.text(r.handledByName()),
                        CsvExport.time(r.handledAt()), r.baseDate(),
                        i.detail().get("newCode") == null ? "" : CsvExport.code(String.valueOf(i.detail().get("newCode"))),   // CHK-004
                        r.demo() ? "Y" : "");
            }
        }
    }
}

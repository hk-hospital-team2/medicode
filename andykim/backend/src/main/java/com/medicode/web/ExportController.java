package com.medicode.web;

import com.medicode.approval.ProposalMapper.Proposal;
import com.medicode.approval.ProposalService;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels.MasterRow;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** CSV 내보내기 (UTF-8 BOM). 보험코드는 승인된 현재 연결 기준이며 앞자리 0을 보존한다. */
@Controller
public class ExportController {

    private final CheckMapper checks;
    private final ProposalService proposals;

    public ExportController(CheckMapper checks, ProposalService proposals) {
        this.checks = checks;
        this.proposals = proposals;
    }

    @GetMapping("/export/master.csv")
    public void master(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String iss,
                       @RequestParam(defaultValue = "") String ln, @RequestParam(defaultValue = "") String g,
                       @RequestParam(defaultValue = "false") boolean tj, HttpServletResponse res) throws IOException {
        try (CSVPrinter p = printer(res, "품목마스터")) {
            p.printRecord("원내코드", "현재 보험코드", "공고 원본 표준코드 열", "승인 변경", "성분명", "규격", "입찰그룹", "퇴장방지",
                "연결 방식", "공식 제품명", "업체", "점검 결과");
            for (MasterRow r : checks.masterSearch(q, iss, ln, g, tj, 0, 100000)) {
                p.printRecord(r.hospCode, text(r.curCode), text(r.stdCol), r.overridden ? "Y" : "", r.ingredient, r.spec, r.groupName,
                    r.toejang, r.linkType, r.productName, r.company, r.rules);
            }
        }
    }

    @GetMapping("/export/changes.csv")
    public void changes(HttpServletResponse res) throws IOException {
        try (CSVPrinter p = printer(res, "연결변경목록")) {
            p.printRecord("원내코드", "이전 코드(폐기)", "새 코드", "근거", "제안자", "제안 시각", "승인자", "승인 시각", "승인 의견");
            for (Proposal x : proposals.approved()) {
                p.printRecord(x.hospCode, text(x.fromCode), text(x.toCode), x.reason, x.proposerName, x.proposedAt, x.decidedBy,
                    x.decidedAt, x.opinion);
            }
        }
    }

    /** 엑셀에서 열어도 앞자리 0이 사라지지 않게 ="코드" 형태로 쓴다. */
    private static String text(String code) {
        return code == null || code.isEmpty() ? "" : "=\"" + code + "\"";
    }

    private static CSVPrinter printer(HttpServletResponse res, String name) throws IOException {
        String file = URLEncoder.encode("MediCode_" + name + "_" + LocalDate.now() + ".csv", StandardCharsets.UTF_8).replace("+", "%20");
        res.setContentType("text/csv; charset=UTF-8");
        res.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + file);
        Writer w = new OutputStreamWriter(res.getOutputStream(), StandardCharsets.UTF_8);
        w.write('﻿');
        return new CSVPrinter(w, CSVFormat.DEFAULT);
    }
}

package com.medicode.web;

import com.medicode.approval.ProposalService;
import com.medicode.audit.AuditService;
import com.medicode.auth.CurrentUser;
import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.bid.BidService;
import com.medicode.check.CheckMapper;
import com.medicode.check.CheckModels;
import com.medicode.check.CheckModels.ItemLink;
import com.medicode.check.CheckModels.WorkRow;
import com.medicode.check.CheckService;
import com.medicode.mfds.MfdsService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

/** 점검 작업: 규칙별 검토 대상 목록 · 입찰 후보 · 처리 이력 · 오른쪽 처리 양식 (프로토타입 B). */
@Controller
public class WorkController {

    private final CheckMapper checks;
    private final CheckService checkService;
    private final BidMapper bids;
    private final BidService bidService;
    private final ProposalService proposals;
    private final AuditService audit;
    private final MfdsService mfds;
    private final CurrentUser currentUser;

    public WorkController(CheckMapper checks, CheckService checkService, BidMapper bids, BidService bidService,
                          ProposalService proposals, AuditService audit, MfdsService mfds, CurrentUser currentUser) {
        this.checks = checks;
        this.checkService = checkService;
        this.bids = bids;
        this.bidService = bidService;
        this.proposals = proposals;
        this.audit = audit;
        this.mfds = mfds;
        this.currentUser = currentUser;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/work";
    }

    @GetMapping("/work")
    public String work(@RequestParam(defaultValue = "CHK-004") String rule, @RequestParam(defaultValue = "") String pr,
                       @RequestParam(defaultValue = "미처리") String st, @RequestParam(required = false) String sel,
                       @RequestParam(defaultValue = "false") boolean all, Model model) {
        CheckModels.Rule r = CheckModels.rule(rule);
        List<WorkRow> rows = checks.workList(r.id(), pr, st);
        if ((sel == null || sel.isBlank()) && !rows.isEmpty()) {
            sel = rows.get(0).hospCode;
        }
        model.addAttribute("page", "work");
        model.addAttribute("rules", CheckModels.RULES);
        model.addAttribute("stats", checkService.ruleStats());
        model.addAttribute("rule", r);
        model.addAttribute("pr", pr);
        model.addAttribute("st", st);
        model.addAttribute("rows", rows);
        model.addAttribute("sel", sel);
        model.addAttribute("all", all);
        model.addAttribute("statuses", CheckModels.STATUSES);
        if (sel != null && !sel.isBlank()) {
            HospItem item = bids.item(sel);
            ItemLink link = checks.link(sel);
            model.addAttribute("item", item);
            model.addAttribute("link", link);
            model.addAttribute("result", checks.result(r.id(), sel));
            model.addAttribute("itemResults", checks.resultsOf(sel));
            model.addAttribute("override", checks.override(sel));
            model.addAttribute("cands", item == null ? List.of() : candRows(item, link));
            model.addAttribute("bidRows", bidService.rowsOfCode(sel));
            model.addAttribute("mfdsMatches", mfds.matchesOf(sel));
            var res = checks.result(r.id(), sel);
            model.addAttribute("groupMembers", res != null && res.groupKey != null ? checks.groupMembers(r.id(), res.groupKey) : List.of());
        }
        model.addAttribute("history", all ? audit.recent(100) : (sel == null ? List.of() : audit.forTarget(sel, 50)));
        model.addAttribute("back", backUrl(r.id(), pr, st, sel));
        return "work";
    }

    /** 입찰 후보 칸: 후속 제품 앞 8자리와 맞는지, 현재 코드인지 표시. */
    private List<Map<String, Object>> candRows(HospItem item, ItemLink link) {
        List<Map<String, Object>> out = new ArrayList<>();
        int i = 1;
        for (String c : item.cands()) {
            boolean succ = link != null && link.succS8 != null && c.startsWith(link.succS8);
            boolean current = link != null && c.equals(link.curCode);
            out.add(Map.of("no", i++, "code", c, "succ", succ, "current", current));
        }
        return out;
    }

    static String backUrl(String rule, String pr, String st, String sel) {
        return UriComponentsBuilder.fromPath("/work").queryParam("rule", rule).queryParam("pr", pr)
            .queryParam("st", st).queryParamIfPresent("sel", java.util.Optional.ofNullable(sel)).build().encode().toUriString();
    }

    @PostMapping("/work/process")
    public String process(@RequestParam String rule, @RequestParam List<String> codes, @RequestParam String status,
                          @RequestParam(defaultValue = "") String memo, @RequestParam String back, RedirectAttributes ra) {
        return ViewSupport.run(ra, back, () -> {
            List<String> done = checkService.process(rule, codes, status, memo, currentUser.require());
            return status + (status.endsWith("아님") ? "으로" : "로") + " 저장했습니다." + (done.size() > 1 ? " (" + done.size() + "건 함께 처리)" : "");
        });
    }

    /** 오른쪽 처리 양식: 처리 구분이 "prop"이면 연결 변경 제안, 아니면 상태 저장. */
    @PostMapping("/work/save")
    public String save(@RequestParam String rule, @RequestParam String code, @RequestParam String kind,
                       @RequestParam(defaultValue = "") String toCode, @RequestParam(defaultValue = "") String memo,
                       @RequestParam String back, RedirectAttributes ra) {
        if ("prop".equals(kind)) {
            return propose(code, toCode, memo, back, ra);
        }
        return process(rule, List.of(code), kind, memo, back, ra);
    }

    @PostMapping("/work/propose")
    public String propose(@RequestParam String code, @RequestParam(defaultValue = "") String toCode,
                          @RequestParam(defaultValue = "") String reason, @RequestParam String back, RedirectAttributes ra) {
        return ViewSupport.run(ra, back, () -> {
            proposals.propose(code, toCode, reason, currentUser.require());
            return "승인함으로 보냈습니다. 제안자가 아닌 승인자가 결재합니다.";
        });
    }
}

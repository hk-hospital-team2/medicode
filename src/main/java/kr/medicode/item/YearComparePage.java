package kr.medicode.item;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 연도별 정기입찰 목록 비교 화면(MDC-009, SCR-05 안의 하위 화면). 담당자·관리자. */
@Controller
@PreAuthorize("hasAnyRole('STAFF','ADMIN')")
public class YearComparePage {

    static final List<String> TABS = List.of("kept", "changed", "gone", "added");

    private final YearCompareService service;

    public YearComparePage(YearCompareService service) {
        this.service = service;
    }

    /**
     * 비교할 두 해를 고른다. 비우면 to 는 가장 늦은 해, from 은 to 바로 앞의 해.
     * years 는 정기 공고가 있는 연도(늦은 순).
     */
    static int[] pick(List<Integer> years, Integer from, Integer to) {
        if (years.size() < 2 && (from == null || to == null)) {
            throw new BidException(HttpStatus.NOT_FOUND, "정기 본공고·퇴장방지 내역서가 있는 해가 두 해 이상이어야 비교할 수 있습니다. "
                    + "지금 있는 해: " + (years.isEmpty() ? "없음" : years) + ". 지난해 내역서를 올리는 법은 data/README.md 3절에 있습니다.");
        }
        int t = to != null ? to : years.get(0);
        int f = from != null ? from : years.stream().filter(y -> y < t).findFirst().orElse(years.get(1));
        return new int[] {f, t};
    }

    @GetMapping("/bids/years")
    public String page(@RequestParam(required = false) Integer from, @RequestParam(required = false) Integer to,
                       @RequestParam(defaultValue = "changed") String tab, Model model) {
        List<Integer> years = service.years();
        model.addAttribute("years", years);
        model.addAttribute("tab", TABS.contains(tab) ? tab : "changed");
        try {
            int[] pair = pick(years, from, to);
            YearDiff d = service.compare(pair[0], pair[1]);
            model.addAttribute("diff", d);
            model.addAttribute("changed", d.kept().stream().filter(YearDiff.Kept::codeChanged).toList());
        } catch (BidException e) {
            model.addAttribute("error", e.getMessage());
        }
        return "item/years";
    }
}

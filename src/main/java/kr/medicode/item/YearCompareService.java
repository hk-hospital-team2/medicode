package kr.medicode.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 연도별 정기입찰 목록 비교(MDC-009). 올린 공고 행(bid_item)에서 바로 센다(읽기만).
 * 원내 품목(hospital_item)은 최근 연도로만 병합하므로, 지난해 목록은 공고를 올리기만 하면 비교할 수 있다.
 */
@Service
@Transactional(readOnly = true)
public class YearCompareService {

    private final BidMapper mapper;

    public YearCompareService(BidMapper mapper) {
        this.mapper = mapper;
    }

    /** 정기 본공고·퇴장방지 공고가 있는 연도(늦은 순) */
    public List<Integer> years() {
        return mapper.regularYears();
    }

    public YearDiff compare(int from, int to) {
        if (from == to) {
            throw new BidException(HttpStatus.BAD_REQUEST, "서로 다른 두 해를 골라 주세요.");
        }
        if (from > to) {
            int t = from;
            from = to;
            to = t;
        }
        Map<String, YearDiff.YearRow> before = list(from);
        Map<String, YearDiff.YearRow> after = list(to);
        List<YearDiff.Kept> kept = new ArrayList<>();
        List<YearDiff.YearRow> added = new ArrayList<>();
        after.forEach((code, row) -> {
            YearDiff.YearRow b = before.get(code);
            if (b == null) {
                added.add(row);
            } else {
                kept.add(new YearDiff.Kept(b, row));
            }
        });
        List<YearDiff.YearRow> gone = before.values().stream().filter(r -> !after.containsKey(r.hospCode())).toList();
        return new YearDiff(from, to, before.size(), after.size(), kept, gone, added);
    }

    private Map<String, YearDiff.YearRow> list(int year) {
        List<YearDiff.YearRow> rows = mapper.yearList(year);
        if (rows.isEmpty()) {
            throw new BidException(HttpStatus.NOT_FOUND, year + "년 정기 본공고·퇴장방지 내역서가 없습니다. "
                    + "입찰 공고 관리에서 그해 내역서를 먼저 올려 주세요(data/README.md 3절).");
        }
        Map<String, YearDiff.YearRow> m = new LinkedHashMap<>();
        rows.forEach(r -> m.put(r.hospCode(), r));
        return m;
    }
}

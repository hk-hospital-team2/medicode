package com.medicode.bid;

import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.bid.BidModels.BidNotice;
import com.medicode.bid.BidModels.BidRow;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.check.CheckService;
import com.medicode.common.BusinessException;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 입찰 내역서 업로드 → 원내코드 기준 병합(중복 제거) → 재점검. 공고 원본 행은 고치지 않는다. */
@Service
public class BidService {

    /** 일산병원_2026_11552_정기공고_0512.xlsx → 연도·공고번호·종류·월일 */
    private static final Pattern NAME = Pattern.compile("_(20\\d{2})_(\\d{4,6})_([^_.]+)(?:_(\\d{4}))?");

    private final BidMapper mapper;
    private final BidExcelReader reader;
    private final CheckService checks;
    private final AuditService audit;

    public BidService(BidMapper mapper, BidExcelReader reader, CheckService checks, AuditService audit) {
        this.mapper = mapper;
        this.reader = reader;
        this.checks = checks;
        this.audit = audit;
    }

    public record NameInfo(int year, String postNo, String kind, LocalDate date) {
    }

    /** 파일 이름에서 공고 정보를 읽는다. 날짜가 없으면 date는 null. */
    public static NameInfo parseName(String fileName) {
        Matcher m = NAME.matcher(fileName == null ? "" : fileName);
        if (!m.find()) {
            return null;
        }
        int year = Integer.parseInt(m.group(1));
        LocalDate d = null;
        if (m.group(4) != null) {
            d = LocalDate.of(year, Integer.parseInt(m.group(4).substring(0, 2)), Integer.parseInt(m.group(4).substring(2)));
        }
        return new NameInfo(year, m.group(2), m.group(3), d);
    }

    @Transactional
    public BidNotice upload(InputStream in, String fileName, String postNo, String kind, LocalDate date, AppUser user,
                            boolean autoRecheck) throws IOException {
        if (postNo == null || postNo.isBlank() || date == null) {
            throw new BusinessException("공고 번호와 공고일을 입력하세요.");
        }
        BidExcelReader.Result res = reader.read(in);
        BidNotice old = mapper.findNotice(postNo.trim());
        if (old != null) {
            mapper.deleteRows(old.noticeId);
            mapper.deleteNotice(old.noticeId);
        }
        BidNotice n = new BidNotice();
        n.postNo = postNo.trim();
        n.kind = (kind == null || kind.isBlank()) ? res.formType : kind.trim();
        n.noticeDate = date;
        n.noticeYear = date.getYear();
        n.fileName = fileName;
        n.formType = res.formType;
        n.rowCount = res.rows.size();
        n.uploadedBy = user == null ? "시스템" : user.name;
        mapper.insertNotice(n);
        for (BidRow r : res.rows) {
            r.noticeId = n.noticeId;
            mapper.insertRow(r);
        }
        audit.log(user, "공고 적재", "공고 " + n.postNo, fileName + " · " + res.formType + " · " + res.rows.size() + "행"
            + (res.errors.isEmpty() ? "" : " · 확인 필요 " + res.errors.size() + "행"));
        merge();
        if (autoRecheck) {
            checks.recheck("공고 적재 후 재점검 (공고 " + n.postNo + ")", user);
        }
        return n;
    }

    /** 가장 최근 연도의 공고를 원내코드 기준으로 합친다. 공고일이 빠른 공고의 값을 기준으로 쓴다. */
    @Transactional
    public int merge() {
        Integer year = mapper.latestYear();
        mapper.clearItems();
        if (year == null) {
            return 0;
        }
        Map<String, HospItem> items = new LinkedHashMap<>();
        Map<String, Set<Long>> notices = new HashMap<>();
        Map<Long, Integer> newCodes = new HashMap<>();
        for (BidRow r : mapper.rowsOfYear(year)) {
            notices.computeIfAbsent(r.hospCode, k -> new HashSet<>()).add(r.noticeId);
            if (items.containsKey(r.hospCode)) {
                continue;
            }
            HospItem h = new HospItem();
            h.hospCode = r.hospCode;
            h.itemYear = year;
            h.stdCol = r.stdCol;
            h.ingredient = r.ingredient;
            h.spec = r.spec;
            h.groupName = r.groupName;
            h.toejang = r.toejang;
            h.formClass = r.formClass;
            h.payType = r.payType;
            h.productName = r.productName;
            h.company = r.company;
            h.candCodes = r.candCodes;
            h.candCompanies = r.candCompanies;
            h.firstNoticeId = r.noticeId;
            h.firstNoticeDate = r.noticeDate;
            items.put(r.hospCode, h);
            newCodes.merge(r.noticeId, 1, Integer::sum);
        }
        for (HospItem h : items.values()) {
            h.appearCount = notices.get(h.hospCode).size();
            mapper.insertItem(h);
        }
        for (BidNotice n : mapper.notices()) {
            if (n.noticeYear == year) {
                mapper.updateNewCodes(n.noticeId, newCodes.getOrDefault(n.noticeId, 0));
            }
        }
        return items.size();
    }

    public List<BidNotice> notices() {
        return mapper.notices();
    }

    public List<BidRow> rowsOfCode(String code) {
        return mapper.rowsOfCode(code);
    }

    /** 연도별 원내코드 비교 (이어짐·빠짐·신규, 이어졌지만 보험코드가 바뀐 코드). */
    public List<YearDiff> yearDiffs() {
        Map<Integer, Map<String, String>> byYear = new LinkedHashMap<>();
        for (BidRow r : mapper.allRows()) {
            byYear.computeIfAbsent(r.noticeYear, k -> new LinkedHashMap<>()).putIfAbsent(r.hospCode, r.stdCol);
        }
        List<Integer> years = new ArrayList<>(byYear.keySet());
        List<YearDiff> out = new ArrayList<>();
        for (int i = 0; i < years.size(); i++) {
            YearDiff d = new YearDiff();
            d.year = years.get(i);
            Map<String, String> cur = byYear.get(d.year);
            d.total = cur.size();
            if (i > 0) {
                Map<String, String> prev = byYear.get(years.get(i - 1));
                d.prevYear = years.get(i - 1);
                for (Map.Entry<String, String> e : cur.entrySet()) {
                    if (prev.containsKey(e.getKey())) {
                        d.kept++;
                        if (!String.valueOf(prev.get(e.getKey())).equals(String.valueOf(e.getValue()))) {
                            d.keptCodeChanged++;
                        }
                    } else {
                        d.added++;
                    }
                }
                for (String c : prev.keySet()) {
                    if (!cur.containsKey(c)) {
                        d.removed++;
                    }
                }
            }
            out.add(d);
        }
        return out;
    }

    public static class YearDiff {
        public int year;
        public Integer prevYear;
        public int total;
        public int kept;
        public int keptCodeChanged;
        public int removed;
        public int added;
    }
}

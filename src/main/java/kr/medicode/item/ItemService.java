package kr.medicode.item;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.item.ItemViews.HospitalInfo;
import kr.medicode.item.ItemViews.ItemDetail;
import kr.medicode.item.ItemViews.ItemFilter;
import kr.medicode.item.ItemViews.ItemPage;
import kr.medicode.item.ItemViews.ItemRow;
import kr.medicode.item.ItemViews.LinkInfo;
import kr.medicode.item.ItemViews.StdInfo;
import kr.medicode.link.LinkMethod;

/**
 * 품목 마스터 목록·상세(MDC-008, SCR-06).
 * 원내코드·보험코드 앞자리, 성분명·제품명 일부로 찾고, 검토 대상(점검 결과)·연결 방식·입찰그룹·퇴장방지로 거른다.
 * 상세는 병원 입찰 정보와 현재 판 심평원 정보를 나란히 보여 주고, 현재 연결과 이전(폐기) 연결을 함께 준다.
 */
@Service
@Transactional(readOnly = true)
public class ItemService {

    public static final int PAGE_SIZE = 100;
    static final int MAX_QUERY_LENGTH = 100;
    static final String UNLINKED = "UNLINKED";

    private static final Pattern RULE_ID = Pattern.compile("(CHK|EXT)-\\d{3}");

    private final ItemMapper mapper;

    public ItemService(ItemMapper mapper) {
        this.mapper = mapper;
    }

    /** 화면·API 입력을 정리한다. 모르는 값은 거르지 않는 것으로 본다 */
    public static ItemFilter filter(String q, String check, String linkMethod, String bidGroup, Boolean exitPrevent) {
        String c = blankToNull(check);
        if (c != null && !"ANY".equals(c) && !"NONE".equals(c) && !RULE_ID.matcher(c).matches()) {
            c = null;
        }
        String m = blankToNull(linkMethod);
        boolean known = m != null && (UNLINKED.equals(m) || LinkMethod.ORDER.stream().anyMatch(x -> x.name().equals(m)));
        return new ItemFilter(normalize(q), c, known ? m : null, blankToNull(bidGroup), Boolean.TRUE.equals(exitPrevent));
    }

    public ItemPage list(ItemFilter f, int page) {
        // 위쪽도 막는다: page=2147483647 이면 (page-1)*100 이 넘쳐 음수 OFFSET → SQL 오류 500
        int safePage = Math.min(Math.max(page, 1), 1_000_000);
        Long versionId = mapper.currentVersionId().orElse(null);
        LocalDate baseDate = versionId == null ? null : mapper.baseDate(versionId);
        ItemFilter sql = f.q() == null ? f : new ItemFilter(escapeLike(f.q()), f.check(), f.linkMethod(), f.bidGroup(),
                f.exitPrevent());
        long total = mapper.count(sql, versionId);
        List<ItemRow> rows = total == 0 ? List.of()
                : mapper.list(sql, versionId, PAGE_SIZE, (safePage - 1) * PAGE_SIZE);
        return new ItemPage(f, safePage, PAGE_SIZE, total, rows, baseDate, mapper.bidGroups());
    }

    /** CSV 내보내기(MDC-023)용: 목록과 같은 조건의 모든 행(최대 EXPORT_MAX) */
    public static final int EXPORT_MAX = 50_000;
    /** 품목 상세 이력 탭에 보이는 처리 기록 수. 더 보려면 이력 화면(/history?target=원내코드) */
    public static final int AUDIT_MAX = 50;

    public List<ItemRow> all(ItemFilter f) {
        Long versionId = mapper.currentVersionId().orElse(null);
        ItemFilter sql = f.q() == null ? f : new ItemFilter(escapeLike(f.q()), f.check(), f.linkMethod(), f.bidGroup(),
                f.exitPrevent());
        return mapper.list(sql, versionId, EXPORT_MAX, 0);
    }

    public Optional<ItemDetail> detail(long itemId) {
        Optional<HospitalInfo> found = mapper.hospital(itemId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        HospitalInfo h = found.get();
        Long versionId = mapper.currentVersionId().orElse(null);
        LocalDate baseDate = versionId == null ? null : mapper.baseDate(versionId);
        List<StdInfo> std = versionId == null || h.insCode() == null ? List.of()
                : cascade(mapper.stdRows(versionId, h.insCode()));
        List<LinkInfo> links = mapper.links(itemId);
        LinkInfo current = links.stream().filter(LinkInfo::isCurrent).findFirst().orElse(null);
        List<LinkInfo> past = links.stream().filter(l -> !l.isCurrent()).toList();
        return Optional.of(new ItemDetail(h, baseDate, std, current, past, mapper.checks(itemId),
                mapper.proposals(itemId), mapper.notices(h.hospCode()), mapper.audits(itemId, AUDIT_MAX)));
    }

    /** 점검 엔진·자동 연결과 같은 순서: 제품코드로 맞은 행이 있으면 그것만, 없으면 대표코드, 그다음 포장코드 */
    public static List<StdInfo> cascade(List<StdInfo> rows) {
        for (String via : List.of("P", "R", "S")) {
            List<StdInfo> hit = rows.stream().filter(r -> via.equals(r.via())).toList();
            if (!hit.isEmpty()) {
                return hit;
            }
        }
        return List.of();
    }

    /** 앞뒤 공백을 지우고, 숫자·붙임표·공백만이면 코드로 보고 붙임표·공백을 지운다. 비면 null */
    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String q = raw.strip();
        String compact = q.replaceAll("[\\s-]", "");
        if (!compact.isEmpty() && compact.chars().allMatch(Character::isDigit)) {
            q = compact;
        } else {
            q = q.replaceAll("\\s+", " ");
        }
        if (q.isEmpty()) {
            return null;
        }
        return q.length() > MAX_QUERY_LENGTH ? q.substring(0, MAX_QUERY_LENGTH) : q;
    }

    /** LIKE 특수문자를 글자 그대로 찾게 막는다(MariaDB 기본 이스케이프 문자 \) */
    static String escapeLike(String q) {
        return q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

package kr.medicode.stdcode;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 표준코드 검색(MDC-005). 현재 판만 대상으로 한다.
 * 숫자만 넣으면 보험코드(제품코드)·표준코드·품목기준코드 앞자리로, 글자가 섞이면 제품명·업체명 일부로 찾는다.
 */
@Service
@Transactional(readOnly = true)
public class StdSearchService {

    public static final int PAGE_SIZE = 100;
    /** 쪽 번호 상한(100만 쪽 = 1억 행). OFFSET 계산이 int 를 넘지 않게 한다 */
    public static final int MAX_PAGE = 1_000_000;
    static final int MAX_QUERY_LENGTH = 100;

    private final StdSearchMapper mapper;

    public StdSearchService(StdSearchMapper mapper) {
        this.mapper = mapper;
    }

    public Optional<StdVersion> currentVersion() {
        return mapper.findCurrentVersion();
    }

    public StdSearchPage search(String rawQuery, int page) {
        String q = normalize(rawQuery);
        // 위쪽도 막는다: page=2147483647 이면 (page-1)*100 이 넘쳐 음수 OFFSET → SQL 오류 500
        int safePage = Math.min(Math.max(page, 1), MAX_PAGE);
        StdVersion version = mapper.findCurrentVersion().orElse(null);
        if (version == null || q.isEmpty()) {
            return new StdSearchPage(version, q, 1, PAGE_SIZE, 0, List.of(), null);
        }
        boolean digits = q.chars().allMatch(Character::isDigit);
        String hint = digits ? tooShortCodeHint(q) : null;
        if (hint != null) {
            return new StdSearchPage(version, q, 1, PAGE_SIZE, 0, List.of(), hint);
        }
        String like = escapeLike(q);
        // 이름 일부 검색은 인덱스를 끝까지 훑어야 해서 건수 세기와 목록 읽기를 따로 하면 두 번 훑는다(드문 이름은 약 1초).
        // 첫 쪽이 한 쪽보다 적게 나오면 그게 전부이므로 건수를 따로 세지 않는다.
        List<StdSearchRow> rows = mapper.search(version.versionId(), like, digits, PAGE_SIZE, (safePage - 1) * PAGE_SIZE);
        long total = safePage == 1 && rows.size() < PAGE_SIZE ? rows.size()
                : mapper.count(version.versionId(), like, digits);
        return new StdSearchPage(version, q, safePage, PAGE_SIZE, total, rows, null);
    }

    /**
     * 너무 짧은 코드는 거의 모든 행이 걸려 느리고 쓸모도 없다(실측: "880" 31만 건 3.8초, "880643" 1.4만 건 0.08초).
     * 숫자는 4자리 이상, 88로 시작하는 표준코드는 업체 자리까지 6자리 이상 받는다.
     */
    static String tooShortCodeHint(String digits) {
        if (digits.length() < 4) {
            return "코드는 4자리 이상 넣어 주세요.";
        }
        if (digits.startsWith("88") && digits.length() < 6) {
            return "표준코드는 대부분 880으로 시작합니다. 6자리 이상 넣어 주세요.";
        }
        return null;
    }

    public Optional<StdCodeDetail> detail(long stdId) {
        return mapper.findDetail(stdId);
    }

    /** 앞뒤 공백과 코드 사이 붙임표·공백을 지운다(예: "6421 00170" → "642100170"). 글자가 섞이면 공백만 정리. */
    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String q = raw.strip();
        String compact = q.replaceAll("[\\s-]", "");
        if (!compact.isEmpty() && compact.chars().allMatch(Character::isDigit)) {
            q = compact;
        } else {
            q = q.replaceAll("\\s+", " ");
        }
        return q.length() > MAX_QUERY_LENGTH ? q.substring(0, MAX_QUERY_LENGTH) : q;
    }

    /** LIKE 특수문자를 글자 그대로 찾게 막는다(MariaDB 기본 이스케이프 문자 \). */
    static String escapeLike(String q) {
        return q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

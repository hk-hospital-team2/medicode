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
        int safePage = Math.max(page, 1);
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
        long total = mapper.count(version.versionId(), like, digits);
        List<StdSearchRow> rows = total == 0 ? List.of()
                : mapper.search(version.versionId(), like, digits, PAGE_SIZE, (safePage - 1) * PAGE_SIZE);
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

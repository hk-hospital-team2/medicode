package kr.medicode.stdcode;

import java.util.List;

/**
 * 표준코드 검색 결과 한 쪽(MDC-005).
 * version 이 null 이면 아직 적재된 판이 없고, q 가 비어 있으면 검색 전이다.
 */
public record StdSearchPage(StdVersion version, String q, int page, int size, long total, List<StdSearchRow> rows) {

    public int totalPages() {
        return total == 0 ? 0 : (int) ((total + size - 1) / size);
    }

    public boolean hasPrev() {
        return page > 1;
    }

    public boolean hasNext() {
        return page < totalPages();
    }

    public boolean searched() {
        return version != null && q != null && !q.isEmpty();
    }
}

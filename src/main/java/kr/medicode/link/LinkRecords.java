package kr.medicode.link;

import java.time.LocalDate;

/** 자동 연결(MDC-010)에서 DB와 주고받는 행들. MyBatis가 열 이름으로 생성자를 고른다. */
public final class LinkRecords {

    private LinkRecords() {
    }

    /** 연결을 판정할 표준코드 판 */
    public record Version(Long versionId, LocalDate baseDate) {
    }

    /** 원내 품목 하나와 지금 연결(없으면 current* 가 null) */
    public record Target(Long itemId, String hospCode, String insCode, String company, Long currentLinkId,
                  String currentMethod, String currentInsCode, String currentRepCode, String currentItemSeq) {
    }

    /**
     * 한 단계에서 맞은 품목. 같은 9자리에 표준코드 행이 여럿이면 대표코드·품목기준코드는 가장 작은 값을 쓴다.
     * companies 는 ②-2 비교용 정리된 업체명들('|'로 이음), companyNames 는 화면용 원래 업체명들.
     */
    public record Match(Long itemId, String repCode, String itemSeq, String companies, String companyNames) {
    }

    /** 새로 넣을 연결 */
    public record NewLink(long itemId, long versionId, String insCode, String method, String repCode, String itemSeq) {
    }
}

package kr.medicode.item;

import java.time.LocalDate;
import java.util.List;

/**
 * 공고 병합 결과(MDC-007, BID-004).
 *
 * @param total    그 해 공고들의 원내코드 수(중복 없이)
 * @param inserted 이번에 새로 생긴 원내 품목
 * @param updated  이미 있던 원내 품목(값을 최신 공고로 고침, 품목 번호는 그대로)
 * @param byNotice 게시일 순 공고별 행 수·처음 나온 원내코드 수·앞 공고에 이미 있던 수
 */
public record BidMergeResult(int year, int total, int inserted, int updated, List<NoticeMerge> byNotice) {

    public record NoticeMerge(String noticeNo, LocalDate postedDate, String kind, int rows, int newCodes,
                              int alreadyIn) {

        public String kindLabel() {
            return BidNotice.kindLabel(kind);
        }
    }
}

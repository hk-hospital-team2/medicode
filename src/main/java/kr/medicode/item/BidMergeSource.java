package kr.medicode.item;

import java.time.LocalDate;

/** 병합에 쓰는 정상 행 하나와 그 공고(게시일 순으로 읽는다). */
public record BidMergeSource(long noticeId, String noticeNo, LocalDate postedDate, String kind, String hospCode,
                             String insCode, String ingredient, String spec, String form, String bidGroup,
                             boolean exitPrevent, String company) {
}

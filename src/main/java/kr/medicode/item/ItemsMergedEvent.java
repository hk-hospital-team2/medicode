package kr.medicode.item;

/**
 * 입찰 공고를 원내 품목으로 병합했다(MDC-007). 원내 품목이 새로 생기거나 값이 바뀌었으므로
 * 현재 판이 있으면 자동 연결(MDC-010) → 재점검(MDC-020, LOAD)을 다시 돌린다. 커밋 뒤에 받는다.
 */
public record ItemsMergedEvent(int year, int total, int inserted, int updated) {
}

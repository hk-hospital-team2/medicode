package kr.medicode.link;

import java.time.LocalDate;

/**
 * 자동 연결 한 번의 결과(LINK-001). 방식별 품목 수와 바뀐 연결 수.
 * packMismatch 는 업체명이 다른 것, packUncomparable 은 어느 한쪽 업체명이 없어 비교할 수 없는 것(둘 다 '확인 필요').
 * changed 는 새로 만들거나 바뀐 연결, unchanged 는 그대로라 판만 새로 적은 연결, manualKept 는 승인으로 바뀌어 건드리지 않은 품목.
 */
public record LinkRunResult(long versionId, LocalDate baseDate, int total, int product, int rep, int packOk,
                           int packMismatch, int packUncomparable, int none, int manualKept, int changed,
                           int unchanged) {

    public int packCheck() {
        return packMismatch + packUncomparable;
    }

    /** 자동으로 연결된 품목(① + ②-1 + ②-2 업체명 같음) */
    public int autoLinked() {
        return product + rep + packOk;
    }
}

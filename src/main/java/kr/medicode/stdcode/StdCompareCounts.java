package kr.medicode.stdcode;

/** 두 판에 모두 있는 코드끼리 비교한 건수(StdCompareMapper.countChanged). */
public record StdCompareCounts(int cancelled, int transferEnded, int companyChanged, int companyNormChanged,
                               int changedTotal) {
}

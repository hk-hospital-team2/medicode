package kr.medicode.stdcode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 두 판 비교 집계 한 건(MDC-004, std_compare).
 * <ul>
 *   <li>added·removed: 새 판에만 있는 코드, 이전 판에만 있는 코드</li>
 *   <li>cancelled·transferEnded·companyChanged: 두 판에 모두 있는 코드 중 새로 취소됨, 새로 양도양수 종료, 업체명 표기가 바뀜</li>
 *   <li>companyNormChanged: 업체명 변경 중 (주)·주식회사·공백 같은 표기 차이를 빼고도 다른 것</li>
 *   <li>changedTotal: 위 세 가지 중 하나라도 해당하는 코드 수(중복 없이), changedRatio 는 이전 판 행 수 대비 %</li>
 *   <li>hospitalAffected: 지금 연결된 원내 품목 중, 연결 코드가 제거·취소·양도양수 종료·업체명 변경된 품목 수</li>
 * </ul>
 */
public record StdCompare(long compareId, long fromVersionId, LocalDate fromBaseDate, int fromRowCount,
                         long toVersionId, LocalDate toBaseDate, int toRowCount,
                         int added, int removed, int cancelled, int transferEnded, int companyChanged,
                         int companyNormChanged, int changedTotal, BigDecimal changedRatio, int hospitalAffected,
                         LocalDateTime createdAt) {
}

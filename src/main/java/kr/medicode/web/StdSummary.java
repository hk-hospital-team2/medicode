package kr.medicode.web;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 대시보드 아래 줄: 현재 표준코드 판과, 그 판을 새 판으로 한 가장 최근 비교(없으면 compare 쪽이 null). */
public record StdSummary(LocalDate baseDate, int rowCount, LocalDate compareFromDate, Integer changedTotal,
                         BigDecimal changedRatio) {
}

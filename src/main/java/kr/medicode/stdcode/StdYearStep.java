package kr.medicode.stdcode;

import java.time.temporal.ChronoUnit;

/**
 * 해마다 바뀐 데이터(MDC-003 ⑤) 한 칸: 적재가 끝난 판을 기준일 순으로 늘어놓았을 때 이웃한 두 판과 그 비교 결과.
 *
 * @param compare 두 판을 아직 비교하지 않았으면 null(화면에서 [비교]로 채움)
 */
public record StdYearStep(StdVersionView from, StdVersionView to, StdCompare compare) {

    /** 두 기준일 사이 날 수 */
    public long days() {
        return ChronoUnit.DAYS.between(from.baseDate(), to.baseDate());
    }

    /** 행 수가 늘어난 양(줄면 음수) */
    public int rowDelta() {
        return to.rowCount() - from.rowCount();
    }
}

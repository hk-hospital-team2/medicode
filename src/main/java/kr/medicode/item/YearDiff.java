package kr.medicode.item;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 연도별 정기입찰 목록 비교(MDC-009, FN-09). 한 해의 목록은 그해 정기 본공고·퇴장방지 공고(정상 행)의 원내코드.
 * 재입찰·추가 공고는 본공고에서 빠진 품목을 다시 내거나 새로 더한 것이라 넣지 않는다.
 */
public record YearDiff(int from, int to, int fromTotal, int toTotal, List<Kept> kept, List<YearRow> gone,
                       List<YearRow> added) {

    /** 한 해 목록의 한 품목. 같은 해 공고 두 곳에 있으면 게시일이 늦은 공고 값 */
    public record YearRow(String hospCode, String insCode, String ingredient, String spec, String bidGroup,
                          boolean exitPrevent, String noticeNo) {
    }

    /** 두 해 모두 있는 품목 */
    public record Kept(YearRow before, YearRow after) {

        public String hospCode() {
            return after.hospCode();
        }

        /** 원내코드는 같은데 보험코드가 바뀐 품목: 해가 바뀌며 제품이 바뀐 것이라 연결을 다시 봐야 한다 */
        @JsonProperty
        public boolean codeChanged() {
            return !Objects.equals(before.insCode(), after.insCode());
        }
    }

    public long codeChangedCount() {
        return kept.stream().filter(Kept::codeChanged).count();
    }

    /** API 응답용 숫자 묶음 */
    public record Counts(int from, int to, int fromTotal, int toTotal, int kept, long keptCodeChanged, int gone,
                         int added) {
    }

    public Counts counts() {
        return new Counts(from, to, fromTotal, toTotal, kept.size(), codeChangedCount(), gone.size(), added.size());
    }
}

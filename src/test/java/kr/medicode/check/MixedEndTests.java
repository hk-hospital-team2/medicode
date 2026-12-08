package kr.medicode.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import kr.medicode.check.CheckRecords.StdRow;
import kr.medicode.check.CheckRecords.Subject;

/** 포장 일부는 취소, 나머지는 양도양수 종료면 사용 가능한 포장이 없으므로 CHK-004로 잡는다. DB 없이 규칙만 본다 */
class MixedEndTests {

    static final LocalDate BASE = LocalDate.of(2026, 12, 1);

    static StdRow row(String std, LocalDate cancel, LocalDate transferEnd) {
        return new StdRow(1L, "P", std, null, "640000001", "200000001", "가짜제약", "가짜제약", "가짜정",
                "500밀리그램", cancel, transferEnd, null);
    }

    @Test
    void cancelledPlusTransferEndedIsCaught() {
        List<StdRow> rows = List.of(row("8806400000017", LocalDate.of(2026, 3, 1), null),
                row("8806400000024", null, LocalDate.of(2026, 6, 30)));
        assertThat(CheckRules.transferEnded(rows, BASE)).isTrue();
        Subject s = new Subject(1L, "T01", "640000001", "500MG", null, null, null, null, "일반약");
        assertThat(CheckRules.chk004(s, rows, List.of(), BASE).causeValue()).isEqualTo("640000001|2026-06-30");
    }

    @Test
    void oneUsablePackIsNotCaught() {
        List<StdRow> rows = List.of(row("8806400000017", LocalDate.of(2026, 3, 1), null),
                row("8806400000024", null, null));
        assertThat(CheckRules.transferEnded(rows, BASE)).isFalse();
    }
}

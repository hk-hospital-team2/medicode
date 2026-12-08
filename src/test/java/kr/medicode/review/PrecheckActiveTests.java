package kr.medicode.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import kr.medicode.item.ItemViews.StdInfo;

/** 승인 전 확인 '취소·양도양수 종료 아님': 취소와 양도양수 종료가 섞여 사용 가능한 포장이 0개면 실패. DB 없이 본다 */
class PrecheckActiveTests {

    static final LocalDate BASE = LocalDate.of(2026, 12, 1);

    static StdInfo row(long id, LocalDate cancel, LocalDate transferEnd) {
        return new StdInfo(id, "P", "880640000001" + id, null, "640000001", "200000001", "가짜정", "가짜제약",
                "500밀리그램", cancel, transferEnd);
    }

    @Test
    void mixedEndFails() {
        var c = ProposalService.active(List.of(row(7, LocalDate.of(2026, 3, 1), null),
                row(8, null, LocalDate.of(2026, 6, 30))), BASE);
        assertThat(c.passed()).isFalse();
    }

    @Test
    void oneUsablePasses() {
        var c = ProposalService.active(List.of(row(7, LocalDate.of(2026, 3, 1), null), row(8, null, null)), BASE);
        assertThat(c.passed()).isTrue();
    }
}

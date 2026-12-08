package kr.medicode.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 승인 전 확인의 '같은 성분(참고)': 일반명코드 9자리(주성분 4 + 함량 2 + 투여·제형 3)로 이전·새 코드를 견준다 */
class IngredientCompareTests {

    @Test
    void sameGenericCodeIsSame() {
        var r = ProposalService.compare(List.of("123401ATB", "999901ATB"), List.of("123401ATB"));
        assertThat(r.level()).isEqualTo("SAME");
        assertThat(r.warn()).isFalse();
    }

    @Test
    void sameIngredientOtherStrengthIsForm() {
        var r = ProposalService.compare(List.of("123401ATB"), List.of("123402ATB"));
        assertThat(r.level()).isEqualTo("FORM");
        assertThat(r.warn()).isTrue();
        assertThat(r.detail()).contains("123401ATB → 123402ATB");
    }

    @Test
    void otherIngredientIsDiff() {
        var r = ProposalService.compare(List.of("123401ATB"), List.of("567801ATB"));
        assertThat(r.level()).isEqualTo("DIFF");
        assertThat(r.warn()).isTrue();
        assertThat(r.detail()).contains("주성분이 다릅니다");
    }

    @Test
    void missingSideIsUnknownAndDoesNotWarn() {
        assertThat(ProposalService.compare(List.of(), List.of("123401ATB")).level()).isEqualTo("UNKNOWN");
        var r = ProposalService.compare(List.of("123401ATB"), List.of());
        assertThat(r.level()).isEqualTo("UNKNOWN");
        assertThat(r.warn()).isFalse();
        assertThat(r.detail()).startsWith("새 코드");
    }
}

package kr.medicode.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import kr.medicode.check.CheckRecords.StdRow;
import kr.medicode.check.CheckRecords.Subject;

/** CHK-012 함량 비교: 단위를 맞추고, 서로 다른 종류(농도와 포장 부피)는 비교하지 않는다. DB 없이 규칙만 본다 */
class SpecAmountTests {

    static boolean flagged(String hospSpec, String officialSpec, String productName) {
        Subject s = new Subject(1L, "T01", "640000001", hospSpec, null, null, null, null, "일반약");
        StdRow r = new StdRow(1L, "P", "8806400000017", null, "640000001", null, "가짜제약", "가짜제약", productName,
                officialSpec, null, null, null);
        return !CheckRules.chk012(List.of(s), Map.of(1L, List.of(r))).isEmpty();
    }

    @Test
    void sameAmountInOtherUnitIsNotFlagged() {
        assertThat(flagged("0.2MG/TAB", "200마이크로그램", "가짜정")).isFalse();
        assertThat(flagged("1L/BAG", "1000밀리리터", "가짜수액")).isFalse();
        assertThat(flagged("500MG/VIA", "0.5그램", "가짜주")).isFalse();
        assertThat(flagged("1,000mg", "1000밀리그램", "가짜정")).isFalse();
    }

    @Test
    void differentKindsAreNotCompared() {
        assertThat(flagged("6MG/ML", "50밀리리터", "가짜현탁용분말")).isFalse();  // 농도 vs 포장 부피
        assertThat(flagged("30CAP/PK", "110마이크로그램", "가짜흡입용캡슐")).isFalse(); // 개수는 함량이 아님
    }

    @Test
    void concentrationFromProductNameCounts() {
        assertThat(flagged("50MG/ML", "70밀리리터", "가짜건조시럽250mg/5mL")).isFalse();
    }

    @Test
    void otherSpellingsAndTotals() {
        assertThat(flagged("1/250MG/TAB", "1밀리그램", "가짜엠정1/250밀리그람")).isFalse();     // 밀리그람
        assertThat(flagged("300IU/3ML/PEN", "300Unit", "가짜펜주")).isFalse();                // Unit = IU
        assertThat(flagged("15mg pfs", "0.3밀리리터", "가짜주50mg/mL")).isFalse();            // 농도 × 부피
        assertThat(flagged("1.34G/1ML", "500밀리리터", "가짜시럽")).isFalse();                // 1ML 은 분모
        assertThat(flagged("250/100MG/TAB", "250밀리그램", "가짜정")).isFalse();             // 복합제 앞 숫자도 mg
        assertThat(CheckRules.amounts("325/37.5MG/TAB").get("mg")).containsExactlyInAnyOrder(325.0, 37.5);
    }

    @Test
    void realDifferenceIsFlagged() {
        assertThat(flagged("250mg", "500mg", "가짜정500밀리그램")).isTrue();
        assertThat(flagged("4MG/VIA", "4.49밀리그램", "가짜주")).isTrue();
    }

    @Test
    void amountsAreNormalized() {
        assertThat(CheckRules.amounts("50MCG/ML/AMP")).containsKeys("mg", "mg/ml");
        assertThat(CheckRules.amounts("500MCI/BTL")).isEmpty();
    }
}

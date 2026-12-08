package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/**
 * 병원 약 목록 CSV 읽기(BidCsvReader). DB 없이 읽기만 본다. 합성 CSV 3개와 정답표는 ImJongSeo/data/README.md 와 같다.
 * 원내코드가 T·E·K 로 시작하는 값은 모두 지어낸 것이다. 시험 파일은 .gitignore 의 *.csv 규칙을 피하려고 이름 끝에 .txt 를 붙였다.
 */
class BidCsvReaderTests {

    private static BidSheet file(String name) throws IOException {
        try (InputStream in = BidCsvReaderTests.class.getResourceAsStream("/item/csv/" + name + ".txt")) {
            return BidCsvReader.read(in);
        }
    }

    private static BidSheet text(String csv) {
        return BidCsvReader.read(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
    }

    private static Map<String, BidRow> byHosp(BidSheet s) {
        return s.rows().stream().filter(r -> !r.error()).collect(Collectors.toMap(BidRow::hospCode, Function.identity()));
    }

    @Test
    void readsAnswerKeyFile90001() throws IOException {
        BidSheet s = file("2026-12-07_90001.csv");
        assertThat(s.problems()).isEmpty();
        assertThat(s.formType()).isEqualTo("ADHOC");
        assertThat(s.normalCount()).isEqualTo(10);
        assertThat(s.errorCount()).isEqualTo(0);
        Map<String, BidRow> m = byHosp(s);
        assertThat(m.get("T0004").insCode()).isEqualTo("012345678");            // 앞자리 0 유지
        assertThat(m.get("T0005").insCodeRaw()).isEqualTo("12345670");          // 8자리는 앞에 0
        assertThat(m.get("T0005").insCode()).isEqualTo("012345670");
        assertThat(m.get("T0006").insCode()).isNull();                          // '없음'
        assertThat(m.get("T0007").insCode()).isNull();                          // 빈칸
        assertThat(s.rows().stream().filter(BidRow::exitPrevent).map(BidRow::hospCode)).containsExactlyInAnyOrder("T0003", "T0008");
        assertThat(m.get("T0007").exitPrevent()).isFalse();                     // 빈 퇴장방지는 N
        assertThat(m.get("T0003").ingredient()).isEqualTo("Test Ingredient C 5mg, 10ml");
        assertThat(m.get("T0008").company()).isNull();
        assertThat(m.get("T0009").ingredient()).isNull();
        assertThat(m.get("T0009").bidGroup()).isNull();
    }

    @Test
    void readsAnswerKeyFile90002ErrorRows() throws IOException {
        BidSheet s = file("2026-12-07_90002.csv");
        assertThat(s.normalCount()).isEqualTo(2);
        assertThat(s.errorCount()).isEqualTo(5);
        List<BidRow> errors = s.rows().stream().filter(BidRow::error).toList();
        assertThat(errors).extracting(BidRow::rowNo).containsExactly(3, 4, 5, 6, 7);
        assertThat(errors.get(0).errorReason()).contains("원내코드");
        assertThat(errors.get(1).errorReason()).contains("2행");
        assertThat(errors.get(2).errorReason()).contains("Y");
        assertThat(errors.get(3).errorReason()).contains("12자");
        assertThat(errors.get(4).errorReason()).contains("너무 깁니다");
    }

    @Test
    void readsAnswerKeyFile90003Cp949() throws IOException {
        BidSheet s = file("2026-12-07_90003.csv");
        assertThat(s.problems()).isEmpty();
        assertThat(s.normalCount()).isEqualTo(6);
        assertThat(s.errorCount()).isEqualTo(0);
        Map<String, BidRow> m = byHosp(s);
        assertThat(m.get("K0001").ingredient()).isEqualTo("아세트아미노펜 500밀리그램");
        assertThat(m.get("K0002").ingredient()).isEqualTo("염화칼륨, 주사액 20ml");
        assertThat(m.get("K0003").ingredient()).isEqualTo("큰따옴표 \"테스트\" 성분");
        assertThat(m.get("K0002").insCode()).isEqualTo("012345692");
        assertThat(m.get("K0004").insCode()).isNull();
        assertThat(m.get("K0005").insCode()).isNull();                          // 영문이 섞인 코드
    }

    @Test
    void reordersColumnsAndIgnoresUnknownColumns() {
        BidSheet s = text("비고,성분명,원내코드,퇴장방지,보험코드\n메모,Test Ingredient Z,T0100,y,998800011\n");
        assertThat(s.problems()).isEmpty();
        BidRow r = s.rows().get(0);
        assertThat(r.hospCode()).isEqualTo("T0100");
        assertThat(r.ingredient()).isEqualTo("Test Ingredient Z");
        assertThat(r.insCode()).isEqualTo("998800011");
        assertThat(r.exitPrevent()).isTrue();                                   // 대소문자 무시
    }

    @Test
    void rejectsMissingRequiredHeader() {
        BidSheet s = text("원내 코드,성분명\nT0100,Test Ingredient Z\n");
        assertThat(s.problems()).isNotEmpty();
        assertThat(s.problems().get(0)).contains("원내코드");
    }

    @Test
    void headerOnlyOrEmptyFileHasProblem() {
        assertThat(text("원내코드,성분명\n").problems()).isNotEmpty();
        assertThat(BidCsvReader.read(new ByteArrayInputStream(new byte[0])).problems()).isNotEmpty();
    }

    @Test
    void quotedNewlineStaysInOneRow() {
        BidSheet s = text("원내코드,성분명\nT0100,\"줄1\n줄2\"\nT0101,Test Ingredient Y\n");
        assertThat(s.rows()).hasSize(2);
        assertThat(s.rows().get(0).ingredient()).isEqualTo("줄1\n줄2");
        assertThat(s.rows().get(0).rowNo()).isEqualTo(2);                       // 행이 시작한 줄
        assertThat(s.rows().get(1).rowNo()).isEqualTo(4);
    }

    @Test
    void sevenDigitInsCodeKeepsRawAndIsNotAnError() {
        BidSheet s = text("원내코드,보험코드\nT0100,1234567\n");
        BidRow r = s.rows().get(0);
        assertThat(r.error()).isFalse();
        assertThat(r.insCodeRaw()).isEqualTo("1234567");
        assertThat(r.insCode()).isNull();
        assertThat(s.problems()).isEmpty();
    }
}

package kr.medicode.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 제품명 표시(MDC-030 ③④). 심평원 원본 제품명에 글자로 박힌 &amp;nbsp; 같은 HTML 개체를 화면에서만 풀어 쓴다.
 * 원본 값은 바꾸지 않는다.
 */
class TextFormatTests {

    final TextFormat text = new TextFormat();

    @Test
    void htmlEntitiesInProductNameAreShownAsPlainText() {
        assertThat(text.name("아우품&nbsp;타이&amp;")).isEqualTo("아우품 타이&");
        assertThat(text.name("주사액&lt;10mL&gt;")).isEqualTo("주사액<10mL>");
    }

    @Test
    void plainOrMissingNameIsLeftAsIs() {
        assertThat(text.name(null)).isNull();
        assertThat(text.name("시연정A 10밀리그램")).isEqualTo("시연정A 10밀리그램");
        assertThat(text.name("")).isEmpty();
    }
}

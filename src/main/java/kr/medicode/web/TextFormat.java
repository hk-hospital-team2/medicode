package kr.medicode.web;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * 화면에 보일 글자 다듬기(MDC-030 ③ 글자 잘림·겹침 없음). 템플릿에서 ${@text.name(값)} 으로 쓴다.
 * 심평원 표준코드 원본 제품명에는 '&amp;nbsp;' 같은 HTML 표기가 글자 그대로 들어 있는 행이 있다(2026-08-31판 1,307행).
 * 그대로 보이면 읽기 어렵고 줄도 바뀌지 않아 표가 화면 밖으로 밀린다. DB 값(원본)은 그대로 두고 보일 때만 바꾼다.
 */
@Component("text")
public class TextFormat {

    public String name(String s) {
        if (s == null || s.indexOf('&') < 0) {
            return s;
        }
        return HtmlUtils.htmlUnescape(s).replace(' ', ' ');
    }
}

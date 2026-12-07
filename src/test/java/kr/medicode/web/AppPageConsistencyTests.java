package kr.medicode.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * /app 화면의 {@code app.js} 가 쓰는 칸 이름(#id)과 탭이 {@code index.html} 에 실제로 있는지 본다.
 * 칸이 하나만 빠져도 그 탭이 통째로 멈추는데, 문법 검사로는 잡히지 않는다. 서버·DB 없이 파일만 읽는다.
 */
class AppPageConsistencyTests {

    private static final Pattern QUOTED_ID = Pattern.compile("['\"]#([A-Za-z][\\w-]*)");
    private static final Pattern ID_LIST = Pattern.compile("\\[((?:'[a-z]{1,2}-[\\w-]+',?)+)\\]\\.forEach");
    private static final Pattern HTML_ID = Pattern.compile("\\bid=\"([^\"]+)\"");
    private static final Pattern DRAW_KEYS = Pattern.compile("const draw=\\(\\)=>\\(\\{([^}]*)\\}\\)");
    private static final Pattern TAB = Pattern.compile("data-s=\"(\\w+)\"");

    private static String read(String path) throws IOException {
        return new String(new ClassPathResource(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    /** js 가 찾는 id 중 html 에 없는 것 */
    static Set<String> missingIds(String js, String html) {
        Set<String> wanted = new LinkedHashSet<>();
        Matcher q = QUOTED_ID.matcher(js);
        while (q.find()) {
            wanted.add(q.group(1));
        }
        Matcher l = ID_LIST.matcher(js);
        while (l.find()) {
            for (String id : l.group(1).split(",")) {
                wanted.add(id.replace("'", "").trim());
            }
        }
        Set<String> present = new LinkedHashSet<>();
        for (String source : List.of(html, js)) {   // 화면을 그릴 때 js 가 스스로 만드는 칸(id="h-save" 등)도 있다
            Matcher h = HTML_ID.matcher(source);
            while (h.find()) {
                present.add(h.group(1));
            }
        }
        wanted.removeAll(present);
        return wanted;
    }

    @Test
    void everyIdUsedByTheScriptExistsInThePage() throws IOException {
        String js = read("static/app/js/app.js");
        String html = read("static/app/index.html");
        assertThat(missingIds(js, html)).as("app.js 가 찾지만 index.html 에 없는 칸").isEmpty();
    }

    @Test
    void everyDrawnScreenHasATabAndASection() throws IOException {
        String js = read("static/app/js/app.js");
        String html = read("static/app/index.html");
        Matcher m = DRAW_KEYS.matcher(js);
        assertThat(m.find()).as("draw 표를 찾지 못함").isTrue();
        Set<String> screens = new LinkedHashSet<>();
        for (String entry : m.group(1).split(",")) {
            screens.add(entry.split(":")[0].trim());
        }
        Set<String> tabs = new LinkedHashSet<>();
        Matcher t = TAB.matcher(html);
        while (t.find()) {
            tabs.add(t.group(1));
        }
        assertThat(screens).as("화면 목록").hasSize(10);
        assertThat(tabs).as("탭").containsAll(screens);
        for (String s : screens) {
            assertThat(html).as("섹션 s-" + s).contains("id=\"s-" + s + "\"");
        }
    }

    @Test
    void checkerReportsAMissingId() {
        String js = "$('#a-ok');$('#a-gone');['b-ok','b-gone'].forEach(id=>$('#'+id))";
        String html = "<input id=\"a-ok\"><input id=\"b-ok\">";
        assertThat(missingIds(js, html)).containsExactlyInAnyOrder("a-gone", "b-gone");
        assertThat(missingIds("$('#a-ok')", html)).isEmpty();
        assertThat(missingIds("$('#made');`<b id=\"made\">`", html)).as("js 가 만드는 칸").isEmpty();
    }
}

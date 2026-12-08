package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import kr.medicode.item.ItemViews.ItemFilter;

/** 급여 조회·제안 뒤 돌아갈 주소: 품목 마스터만 허용하고 바깥 주소는 버린다 */
class ItemBackTests {

    @Test
    void keepsItemsUrlWithFilter() {
        String url = new ItemFilter("아세트", "CHK-002", null, "마약", true).url(2, 7L, "link");
        assertThat(ItemFilter.back(url)).isEqualTo(url);
        assertThat(ItemFilter.back("/items")).isEqualTo("/items");
    }

    @Test
    void dropsOtherUrls() {
        assertThat(ItemFilter.back(null)).isNull();
        assertThat(ItemFilter.back("//evil.example/items")).isNull();
        assertThat(ItemFilter.back("https://evil.example")).isNull();
        assertThat(ItemFilter.back("/items/../logout")).isNull();
        assertThat(ItemFilter.back("/items?q=a\r\nSet-Cookie:x")).isNull();
    }
}

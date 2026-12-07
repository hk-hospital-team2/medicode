package com.medicode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medicode.bid.BidService;
import com.medicode.common.Texts;
import com.medicode.stdcode.StdService;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** DB 없이 돌릴 수 있는 규칙 단위 시험 (GitHub Actions에서도 실행). */
class RulesTest {

    @Test
    void 보험코드는_9자리_숫자만_인정한다() {
        assertTrue(Texts.isCode9("642901191"));
        assertTrue(Texts.isCode9("051500171"));   // 앞자리 0 보존
        assertFalse(Texts.isCode9("64290119"));
        assertFalse(Texts.isCode9("XPAVG1-S"));
        assertFalse(Texts.isCode9(null));
    }

    @Test
    void 양도양수_종료일은_9999로_시작하면_종료가_아니다() {
        assertTrue(Texts.finite("2026-05-20"));
        assertFalse(Texts.finite("9999-12-31"));
        assertFalse(Texts.finite(""));
        assertFalse(Texts.finite(null));
    }

    @Test
    void 업체명은_법인_표기와_공백을_지우고_비교한다() {
        assertEquals(Texts.companyKey("한국쿄와기린(주)"), Texts.companyKey("한국쿄와기린 주식회사"));
        assertEquals(Texts.companyKey("㈜한국팜비오"), Texts.companyKey("(주)한국팜비오"));
        assertEquals("한국비엠에스제약", Texts.companyKey("(유)한국비엠에스제약"));
        assertFalse(Texts.companyKey("명인제약").equals(Texts.companyKey("환인제약(주)")));
    }

    @Test
    void 업체명은_붙임표를_지우고_한쪽이_포함되면_같다_I19() {
        assertTrue(Texts.sameCompany("(주)사노피-아벤티스코리아", "(주)사노피아벤티스코리아"));
        assertTrue(Texts.sameCompany("GSK", "gsk코리아"));
        assertFalse(Texts.sameCompany("한국희귀의약품센터", "한국희귀필수의약품센터"));
        assertFalse(Texts.sameCompany(null, "한림제약주식회사"));
        assertFalse(Texts.sameCompany("(주)", "한림제약"));
    }

    @Test
    void 함량_숫자를_뽑는다() {
        assertEquals(Set.of("2", "0.5"), Texts.nums("2MG/0.5ML/AMP"));
        assertEquals(Set.of("1000"), Texts.nums("1,000ml"));
    }

    @Test
    void 공고_파일_이름에서_공고_정보를_읽는다() {
        BidService.NameInfo a = BidService.parseName("일산병원_2026_11552_정기공고_0512.xlsx");
        assertEquals("11552", a.postNo());
        assertEquals("정기공고", a.kind());
        assertEquals(LocalDate.of(2026, 5, 12), a.date());
        BidService.NameInfo b = BidService.parseName("일산병원_2026_11449_정기.xlsx");
        assertEquals("11449", b.postNo());
        assertNull(b.date());
    }

    @Test
    void 표준코드_파일_이름에서_기준일을_읽는다() {
        assertEquals(LocalDate.of(2026, 8, 31), StdService.dateFromName("건강보험심사평가원_약가마스터_의약품표준코드_20260831.csv"));
        assertNull(StdService.dateFromName("표준코드.csv"));
    }
}

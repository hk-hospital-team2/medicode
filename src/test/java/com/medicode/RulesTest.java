package com.medicode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.medicode.bid.BidService;
import com.medicode.common.BusinessException;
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
    void 검색어의_퍼센트와_밑줄은_글자_그대로_찾는다() {
        assertEquals("\\%", Texts.likeEscape("%"));
        assertEquals("\\_", Texts.likeEscape("_"));
        assertEquals("a\\\\b", Texts.likeEscape("a\\b"));
        assertEquals("휴메트린", Texts.likeEscape("휴메트린"));
    }

    @Test
    void 근거는_1000자까지_넘으면_자르지_않고_거절한다() {
        Texts.requireMaxLength("가".repeat(1000), "근거는");
        Texts.requireMaxLength(null, "근거는");
        BusinessException e = assertThrows(BusinessException.class, () -> Texts.requireMaxLength("가".repeat(1001), "근거는"));
        assertTrue(e.getMessage().contains("1,000자") && e.getMessage().contains("1,001자"));
    }

    @Test
    void 심평원_날짜는_yyyy_MM_dd로_맞추고_없는_날짜는_그_달_마지막_날() {
        assertEquals("2026-06-30", Texts.normDate("20260630"));
        assertEquals("2025-03-02", Texts.normDate("2025-03-02"));
        assertEquals("2011-11-30", Texts.normDate("20111131"));     // 원본에 있는 11월 31일
        assertEquals("2024-02-29", Texts.normDate("2024-02-31"));
        assertEquals("9999-12-31", Texts.normDate("9999-12-31"));   // 종료 없음은 그대로
        assertNull(Texts.normDate(" "));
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
        assertNull(StdService.dateFromName("x_20261399.csv"));   // 없는 날짜면 오류 대신 null → 기준일 입력 안내
        assertNull(StdService.dateFromName("x_20260231.csv"));
    }
}

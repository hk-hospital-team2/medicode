package com.medicode.link;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medicode.bid.BidModels.HospItem;
import com.medicode.stdcode.StdModels.StdRow;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 미연결 후보 제시(MDC-011): 성분명 정규화 · 규격 숫자 비교 · 후보 점수. */
class CandidateServiceTest {

    @Test
    void 성분명_정규화() {
        assertEquals(List.of("sodium chloride"), CandidateService.keys("Sodium chloride 1g"));
        assertEquals(List.of("peracetic acid", "peracetic"), CandidateService.keys("(임대용)Peracetic Acid 875ml/btl"));
        assertEquals(List.of("mannitol"), CandidateService.keys("D-Mannitol 20% 100ml/bag"));
        assertEquals(List.of("carboxymethylcellulose"), CandidateService.keys("Carboxymethylcellulose Na 1G"));
    }

    @Test
    void 규격_숫자를_같은_단위로() {
        assertArrayEquals(new double[] {25000, 1}, CandidateService.amount("25KG/BOX"));
        assertArrayEquals(new double[] {875, 2}, CandidateService.amount("875밀리리터"));
        assertArrayEquals(new double[] {1000, 2}, CandidateService.amount("1L/BTL"));
        assertArrayEquals(new double[] {450, 1}, CandidateService.amount("450그램"));
    }

    @Test
    void 배운_사전과_기본_사전으로_한글_성분명() {
        CandidateMapper.Pair p = new CandidateMapper.Pair();
        p.en = "Potassium CHLOride(서방정) 600mg/tab";
        p.ko = "케이콘틴서방정(염화칼륨)";
        Map<String, Set<String>> learned = CandidateService.learn(List.of(p));
        assertEquals(Set.of("염화칼륨"), learned.get("potassium chloride"));
        assertEquals(List.of("바셀린"), CandidateService.koreanTerms("Vaselin 1g", Map.of()));
        assertEquals(List.of(), CandidateService.koreanTerms("Unknownium 1g", Map.of()));
    }

    @Test
    void 규격이_같은_후보가_먼저() {
        HospItem it = new HospItem();
        it.hospCode = "X";
        it.ingredient = "Vaselin 1g";
        it.spec = "450G/BTL";
        it.payType = "급여";
        List<CandidateService.Candidate> c = CandidateService.rank(it, List.of("바셀린"),
            List.of(row("8806232000212", "232000212", null, "대봉백색바셀린(원료)", "450그램"),
                row("8800000000017", "000000001", "600000001", "어떤바셀린연고", "20그램"),
                row("8800000000024", "000000002", null, "취소안된다른약", "450그램")));
        assertEquals(2, c.size());
        assertEquals("232000212", c.get(0).code());
        assertEquals(100, c.get(0).score());   // 성분 50 + 규격 40 + 주성분 표기 10
        assertTrue(c.get(0).reasons().get(1).startsWith("규격 같음"));
        assertEquals("600000001", c.get(1).code());
    }

    @Test
    void 더_긴_성분명의_일부는_일치로_보지_않음() {
        assertTrue(CandidateService.contains("빙초산(아세트산)", "아세트산"));
        assertTrue(!CandidateService.contains("페라스텔원샷액(과아세트산액)", "아세트산"));
    }

    private static StdRow row(String std, String std9, String product, String name, String spec) {
        StdRow r = new StdRow();
        r.stdCode = std;
        r.std9 = std9;
        r.productCode = product;
        r.productName = name;
        r.company = "업체";
        r.spec = spec;
        return r;
    }
}

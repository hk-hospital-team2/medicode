package com.medicode.demo;

import com.medicode.bid.BidModels.BidRow;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.common.BusinessException;
import com.medicode.demo.DemoMapper.Pick;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 정답을 심어 둔 시연용 가상 품목 (MDC-025 정확도 측정 · MDC-013 CHK-002 · MDC-018 CHK-010).
 * <p>
 * 원내코드는 모두 ZDEMO-로 시작한다. 보험코드는 현재 심평원 판에서 조건에 맞는 실제 코드를 골라 쓰고
 * (판이 바뀌어도 같은 시나리오를 만들 수 있게), 병원 품목이 이미 쓰는 코드는 쓰지 않는다.
 * 각 품목에는 "이 규칙에 걸려야 한다"는 정답(expected)이 있다. 걸리면 안 되는 품목(정답 없음)도 함께 두어 오탐을 잰다.
 */
@Component
public class DemoScenarios {

    public static final String PREFIX = "ZDEMO-";
    /** 심평원에 없는 9자리 코드 (CHK-002). 적재된 판에 실제로 없는지 만들 때 확인한다. */
    static final List<String> ABSENT = List.of("999990011", "999990022", "999990033", "999990044");

    /**
     * @param code     원내코드 (ZDEMO-xx)
     * @param title    시나리오 설명
     * @param expected 걸려야 하는 규칙 (비어 있으면 아무 규칙에도 걸리면 안 됨)
     * @param screen   설정 화면에서 넣는 화면 시연용 품목인지 (CHK-002·CHK-010)
     * @param item     병원 품목
     * @param rows     같은 해 공고 행 (CHK-006용, 없으면 빈 목록)
     */
    public record Scenario(String code, String title, Set<String> expected, boolean screen, HospItem item, List<BidRow> rows) {
    }

    private final DemoMapper mapper;

    public DemoScenarios(DemoMapper mapper) {
        this.mapper = mapper;
    }

    public List<Scenario> build(long versionId, int year) {
        List<Pick> normal = need(mapper.normal(versionId, 8), 8, "사용 중인 일반 제품");
        List<Pick> narc = need(mapper.special(versionId, "마약", 2), 2, "마약 제품");
        List<Pick> hanoe = need(mapper.special(versionId, "한외마약포함", 1), 1, "한외마약 제품");
        List<Pick> cancel = need(mapper.canceled(versionId, 1), 1, "허가 취소 제품");
        List<Pick> transfer = need(mapper.transferred(versionId, 1), 1, "양도양수 종료 제품");
        List<Pick> pack = need(mapper.packOnly(versionId, 2), 2, "포장 표준코드로만 맞는 코드");
        List<String> absent = ABSENT.stream().filter(c -> mapper.used(versionId, c) == 0).limit(2).toList();
        if (absent.size() < 2) {
            throw new BusinessException("심평원에 없는 가상 코드를 만들지 못했습니다.");
        }

        List<Scenario> s = new ArrayList<>();
        // 정상: 아무 규칙에도 걸리면 안 된다
        s.add(sc(1, "정상 연결 (제품코드 · 업체명·규격 일치)", Set.of(), false, year, normal.get(0), normal.get(0).code, "일반약 1그룹"));
        // CHK-001 코드 형식
        s.add(sc(2, "CHK-001 · 보험코드 대신 '원료'", Set.of("CHK-001"), false, year, normal.get(1), "원료", "일반약 1그룹"));
        s.add(sc(3, "CHK-001 · 엑셀에서 앞자리 0이 빠진 8자리", Set.of("CHK-001"), false, year, normal.get(1),
            stripLeading(normal.get(1).code), "일반약 1그룹"));
        // CHK-002 공식 목록 미등록 (화면 시연)
        s.add(sc(4, "CHK-002 · 심평원에 없는 9자리 코드", Set.of("CHK-002"), true, year, null, absent.get(0), "일반약 2그룹"));
        s.add(sc(5, "CHK-002 · 심평원에 없는 9자리 코드 (2)", Set.of("CHK-002"), true, year, null, absent.get(1), "주사제 1그룹"));
        // CHK-010 마약 표시 (화면 시연)
        s.add(sc(6, "CHK-010 · 공식 마약인데 병원 입찰그룹에 마약 표시 없음", Set.of("CHK-010"), true, year, narc.get(0), narc.get(0).code, "일반약 2그룹"));
        s.add(sc(7, "CHK-010 정상 · 공식 마약 + 마약 입찰그룹", Set.of(), true, year, narc.get(1), narc.get(1).code, "마약 1그룹"));
        s.add(sc(8, "CHK-010 정상 · 한외마약은 마약 표시 대상 아님", Set.of(), true, year, hanoe.get(0), hanoe.get(0).code, "일반약 2그룹"));
        s.add(sc(9, "CHK-010 · 마약 입찰그룹인데 공식 마약 아님", Set.of("CHK-010"), true, year, normal.get(2), normal.get(2).code, "마약 2그룹"));
        // CHK-003 허가 취소 · CHK-004 양도양수 종료
        s.add(sc(10, "CHK-003 · 모든 포장이 허가 취소된 코드", Set.of("CHK-003"), false, year, cancel.get(0), cancel.get(0).code, "일반약 1그룹"));
        s.add(sc(11, "CHK-004 · 양도양수로 사용이 끝난 옛 업체 코드", Set.of("CHK-004"), false, year, transfer.get(0), transfer.get(0).code, "일반약 1그룹"));
        // CHK-005 중복 후보 (같은 코드 두 품목)
        s.add(sc(12, "CHK-005 · 같은 보험코드를 쓰는 원내코드 ①", Set.of("CHK-005"), false, year, normal.get(3), normal.get(3).code, "일반약 1그룹"));
        s.add(sc(13, "CHK-005 · 같은 보험코드를 쓰는 원내코드 ②", Set.of("CHK-005"), false, year, normal.get(3), normal.get(3).code, "일반약 1그룹"));
        // CHK-012 함량 비교
        Scenario strength = sc(14, "CHK-012 · 병원 규격 숫자가 공식 규격과 다름", Set.of("CHK-012"), false, year, normal.get(4), normal.get(4).code, "일반약 1그룹");
        strength.item().spec = "999밀리그램";
        s.add(strength);
        // LINK 업체명 확인
        Scenario other = sc(15, "LINK · 포장코드로만 맞고 업체명이 다름", Set.of("LINK"), false, year, pack.get(0), pack.get(0).code, "일반약 1그룹");
        other.item().company = "가상제약(주)";
        s.add(other);
        s.add(sc(16, "LINK 정상 · 포장코드로만 맞지만 업체명 일치", Set.of(), false, year, pack.get(1), pack.get(1).code, "일반약 1그룹"));
        // CHK-006 원내코드 제품 변경 (같은 해 공고마다 다른 보험코드)
        Scenario change = sc(17, "CHK-006 · 같은 해 공고마다 다른 보험코드", Set.of("CHK-006"), false, year, normal.get(5), normal.get(5).code, "일반약 1그룹");
        change.rows().add(row(change.code(), normal.get(6).code));
        change.rows().add(row(change.code(), normal.get(5).code));
        s.add(change);
        s.add(sc(18, "CHK-006 정상 · 공고가 여러 번이어도 같은 보험코드", Set.of(), false, year, normal.get(7), normal.get(7).code, "일반약 1그룹"));
        s.get(17).rows().add(row(s.get(17).code(), normal.get(7).code));
        s.get(17).rows().add(row(s.get(17).code(), normal.get(7).code));
        return s;
    }

    private static Scenario sc(int no, String title, Set<String> expected, boolean screen, int year, Pick p, String code, String group) {
        HospItem h = new HospItem();
        h.hospCode = PREFIX + String.format("%02d", no);
        h.itemYear = year;
        h.stdCol = code;
        h.ingredient = "[시연용] " + (p == null ? "가상 약품" : p.productName);
        h.spec = p == null ? "10밀리그램" : p.spec;
        h.groupName = group;
        h.toejang = "";
        h.company = p == null ? "가상제약(주)" : p.company;
        h.productName = p == null ? "가상 약품" : p.productName;
        h.appearCount = 1;
        h.demo = true;
        return new Scenario(h.hospCode, title, expected, screen, h, new ArrayList<>());
    }

    private static BidRow row(String hospCode, String std) {
        BidRow r = new BidRow();
        r.hospCode = hospCode;
        r.stdCol = std;
        return r;
    }

    private static String stripLeading(String code) {
        String s = code.replaceFirst("^0+", "");
        return s.length() == code.length() ? code.substring(1) : s;
    }

    private static List<Pick> need(List<Pick> list, int n, String what) {
        if (list.size() < n) {
            throw new BusinessException("가상 품목을 만들 " + what + "을(를) 현재 심평원 판에서 찾지 못했습니다.");
        }
        return list;
    }
}

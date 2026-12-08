package kr.medicode.stdcode;

import java.util.ArrayList;
import java.util.List;

/**
 * 두 판 비교에서 "병원 영향 품목" 한 줄(MDC-004). 지금 연결 코드가 이전 판에서 무엇이 바뀌었는지 함께 담는다.
 * 같은 품목이 여러 행(9자리·제품코드·대표코드)으로 맞으면 바뀐 점을 모두 모은다.
 */
public record StdAffectedItem(long itemId, String hospCode, String ingredient, String spec, String insCode,
                              boolean removed, boolean cancelled, boolean transferEnded, boolean companyChanged,
                              boolean companyNormChanged, boolean demo) {

    /** 업체명 표기만 바뀐 것뿐인지((주)·주식회사·공백 차이). 화면에서 흐리게 보여 준다 */
    public boolean notationOnly() {
        return !removed && !cancelled && !transferEnded && !companyNormChanged;
    }

    /** 화면에 보여 줄 바뀐 점(새 판에서 빠짐 · 취소 · 양도양수 종료 · 업체 바뀜 · 업체명 표기만 바뀜) */
    public List<String> changes() {
        List<String> out = new ArrayList<>();
        if (removed) {
            out.add("새 판에서 빠짐");
        }
        if (cancelled) {
            out.add("취소");
        }
        if (transferEnded) {
            out.add("양도양수 종료");
        }
        if (companyNormChanged) {
            out.add("업체 바뀜");
        } else if (companyChanged) {
            out.add("업체명 표기만 바뀜");
        }
        return out;
    }
}

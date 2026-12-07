package kr.medicode.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import kr.medicode.common.MedicodeProperties;
import kr.medicode.stdcode.StdSearchService;
import kr.medicode.stdcode.StdVersion;

/**
 * 모든 화면 위 띠에 들어가는 값(FN-30): 병원 표기(MDC-028: 일산병원 공개 자료를 모델로 한 가상 병원),
 * 지금 표준코드 판의 기준일, 지금 주소(메뉴 강조용).
 */
@ControllerAdvice
public class GlobalModel {

    private final MedicodeProperties properties;
    private final StdSearchService std;
    private final kr.medicode.external.MfdsService mfds;

    public GlobalModel(MedicodeProperties properties, StdSearchService std, kr.medicode.external.MfdsService mfds) {
        this.properties = properties;
        this.std = std;
        this.mfds = mfds;
    }

    /** 식약처 자동 수집이 마지막에 실패했으면 그 수집(모든 화면 위 알림 띠). 실패가 아니면 null */
    @ModelAttribute("mfdsFailure")
    public kr.medicode.external.MfdsViews.Fetch mfdsFailure() {
        return mfds.lastFailure().orElse(null);
    }

    /** 지금 표준코드 판의 기준일. 판이 없으면 null(위 띠에 '판 없음') */
    @ModelAttribute("stdBaseDate")
    public java.time.LocalDate stdBaseDate() {
        return std.currentVersion().map(StdVersion::baseDate).orElse(null);
    }

    @ModelAttribute("hospitalLabel")
    public String hospitalLabel() {
        return properties.hospitalLabel();
    }

    /** 지금 화면 주소(앱 경로 제외). 왼쪽 메뉴에서 지금 메뉴를 강조할 때 쓴다(MDC-030). */
    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        return uri.startsWith(context) ? uri.substring(context.length()) : uri;
    }
}

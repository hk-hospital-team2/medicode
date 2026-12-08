package kr.medicode.web;

import java.util.Map;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import kr.medicode.common.MedicodeProperties;
import kr.medicode.external.MfdsService;
import kr.medicode.stdcode.StdSearchService;
import kr.medicode.stdcode.StdVersion;

/**
 * 모든 화면 위 띠에 들어가는 값(FN-30): 병원 표기(MDC-028: 일산병원 공개 자료를 모델로 한 가상 병원),
 * 지금 표준코드 판의 기준일, 식약처 수집 실패 알림, 지금 주소(메뉴 강조용).
 * 화면을 그릴 때만 넣는다. JSON API·redirect 요청은 화면이 없으므로 DB를 묻지 않는다
 * (@ModelAttribute 로 두면 모든 요청마다 두 번씩 조회했다).
 */
@Configuration
public class GlobalModel implements HandlerInterceptor, WebMvcConfigurer {

    private final MedicodeProperties properties;
    private final StdSearchService std;
    private final MfdsService mfds;

    public GlobalModel(MedicodeProperties properties, StdSearchService std, MfdsService mfds) {
        this.properties = properties;
        this.std = std;
        this.mfds = mfds;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView mv) {
        if (mv == null || (mv.getViewName() != null && mv.getViewName().startsWith("redirect:"))) {
            return;
        }
        Map<String, Object> model = mv.getModel();
        model.putIfAbsent("hospitalLabel", properties.hospitalLabel());
        model.putIfAbsent("currentPath", currentPath(request));
        // 오류·로그인 화면은 판 기준일·수집 실패를 안 그린다. DB 장애 때 오류 화면까지 깨지지 않게 묻지 않는다
        if (request.getDispatcherType() == DispatcherType.ERROR || "/login".equals(currentPath(request))) {
            return;
        }
        // 판이 없으면 null(위 띠에 '판 없음'), 마지막 수집이 실패가 아니면 null(알림 띠 없음)
        model.putIfAbsent("stdBaseDate", std.currentVersion().map(StdVersion::baseDate).orElse(null));
        model.putIfAbsent("mfdsFailure", mfds.lastFailure().orElse(null));
    }

    /** 지금 화면 주소(앱 경로 제외). 왼쪽 메뉴에서 지금 메뉴를 강조할 때 쓴다(MDC-030). */
    static String currentPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        return uri.startsWith(context) ? uri.substring(context.length()) : uri;
    }
}

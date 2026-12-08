package kr.medicode.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import kr.medicode.common.MedicodeProperties;
import kr.medicode.stdcode.StdSearchService;
import kr.medicode.stdcode.StdVersion;
import kr.medicode.user.UserMapper;

/**
 * 모든 화면 위 띠에 들어가는 값(FN-30): 병원 표기(MDC-028: 일산병원 공개 자료를 모델로 한 가상 병원),
 * 지금 표준코드 판의 기준일, 지금 주소(메뉴 강조용).
 */
@ControllerAdvice
public class GlobalModel {

    private final MedicodeProperties properties;
    private final StdSearchService std;
    private final NavMapper nav;
    private final UserMapper users;

    public GlobalModel(MedicodeProperties properties, StdSearchService std, NavMapper nav, UserMapper users) {
        this.properties = properties;
        this.std = std;
        this.nav = nav;
        this.users = users;
    }

    /** 왼쪽 타일 메뉴·안내 띠의 숫자(통합 주황색 UI). 로그인 전 화면에서는 세지 않는다. */
    @ModelAttribute("nav")
    public NavCounts nav(HttpServletRequest request) {
        return request.getUserPrincipal() == null ? NavCounts.EMPTY : nav.counts();
    }

    /** 위 띠에 보이는 로그인한 사람의 이름(없으면 아이디) */
    @ModelAttribute("myName")
    public String myName(HttpServletRequest request) {
        if (request.getUserPrincipal() == null) {
            return null;
        }
        String login = request.getUserPrincipal().getName();
        return users.findByLoginId(login).map(u -> u.displayName()).orElse(login);
    }

    /** 위 띠 오른쪽 끝의 오늘 날짜 */
    @ModelAttribute("today")
    public java.time.LocalDate today() {
        return java.time.LocalDate.now();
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

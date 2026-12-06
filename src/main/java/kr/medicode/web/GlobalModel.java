package kr.medicode.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import kr.medicode.common.MedicodeProperties;

/** 모든 화면에 병원 표기(MDC-028: 일산병원 공개 자료를 모델로 한 가상 병원)와 지금 주소(메뉴 강조용)를 넣는다. */
@ControllerAdvice
public class GlobalModel {

    private final MedicodeProperties properties;

    public GlobalModel(MedicodeProperties properties) {
        this.properties = properties;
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

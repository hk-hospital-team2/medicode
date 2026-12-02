package kr.medicode.web;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import kr.medicode.common.MedicodeProperties;

/** 모든 화면에 병원 표기를 넣는다(MDC-028: 일산병원 공개 자료를 모델로 한 가상 병원). */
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
}

package com.medicode.common;

/** 화면에 그대로 안내할 수 있는 업무 오류 (권한 없음, 형식 오류 등). */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}

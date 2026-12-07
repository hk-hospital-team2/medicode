package com.medicode.common;

import org.springframework.security.access.AccessDeniedException;

/**
 * 역할이 없는 요청 (MDC-002). Spring Security가 403으로 응답하고, 접근 거부 처리기가 감사 이력에 남긴다.
 * 화면 버튼은 미리 막혀 있으므로, 이 예외는 주소를 직접 호출하는 등 우회 요청에서만 난다.
 */
public class PermissionDeniedException extends AccessDeniedException {

    public PermissionDeniedException(String message) {
        super(message);
    }
}

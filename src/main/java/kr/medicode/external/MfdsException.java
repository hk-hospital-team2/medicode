package kr.medicode.external;

import org.springframework.http.HttpStatus;

/**
 * 바깥 공공 API(식약처 수집 MDC-027, 심평원 급여 조회 MDC-026) 실패. 메시지는 화면·기록에 그대로 쓰므로 인증 키·요청 주소를 넣지 않는다.
 * 원래 예외를 cause 로 달지도 않는다(그 메시지에 키가 든 주소가 들어 있을 수 있다).
 */
public class MfdsException extends RuntimeException {

    private final HttpStatus status;

    /** 바깥 API 실패: 502 */
    public MfdsException(String message) {
        this(HttpStatus.BAD_GATEWAY, message);
    }

    /** 이미 수집 중·현재 판 없음처럼 바깥 API 탓이 아닌 것: 409 */
    public MfdsException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}

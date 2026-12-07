package kr.medicode.external;

import org.springframework.http.HttpStatus;

/** 식약처 수집을 할 수 없을 때. 메시지에는 인증키·호출 주소를 넣지 않는다. */
public class MfdsException extends RuntimeException {

    private final HttpStatus status;

    public MfdsException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}

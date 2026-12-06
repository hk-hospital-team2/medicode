package kr.medicode.review;

import org.springframework.http.HttpStatus;

/** 처리할 수 없을 때(근거 없음 400, 대상 없음 404, 이미 처리·해소 409). 화면·API가 상태 코드와 문장을 그대로 보여 준다. */
public class HandleException extends RuntimeException {

    private final HttpStatus status;

    public HandleException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}

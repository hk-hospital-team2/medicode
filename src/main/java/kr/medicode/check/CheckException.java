package kr.medicode.check;

import org.springframework.http.HttpStatus;

/** 점검을 돌릴 수 없을 때(현재 판 없음 등). 화면·API가 상태 코드와 문장을 그대로 보여 준다. */
public class CheckException extends RuntimeException {

    private final HttpStatus status;

    public CheckException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}

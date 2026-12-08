package kr.medicode.stdcode;

import java.util.List;

import org.springframework.http.HttpStatus;

/** 표준코드 적재를 시작할 수 없을 때(400 형식 다름, 409 같은 기준일·적재 중). 화면에 그대로 안내한다. */
public class StdLoadException extends RuntimeException {

    private final HttpStatus status;
    private final List<String> reasons;

    public StdLoadException(HttpStatus status, String message, List<String> reasons) {
        super(message);
        this.status = status;
        this.reasons = List.copyOf(reasons);
    }

    public StdLoadException(HttpStatus status, String message) {
        this(status, message, List.of());
    }

    public HttpStatus status() {
        return status;
    }

    public List<String> reasons() {
        return reasons;
    }
}

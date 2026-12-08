package kr.medicode.item;

import java.util.List;

import org.springframework.http.HttpStatus;

/** 내역서를 올리거나 병합할 수 없을 때(400 양식 다름, 409 같은 공고). 화면에 그대로 안내한다. */
public class BidException extends RuntimeException {

    private final HttpStatus status;
    private final List<String> reasons;

    public BidException(HttpStatus status, String message, List<String> reasons) {
        super(message);
        this.status = status;
        this.reasons = List.copyOf(reasons);
    }

    public BidException(HttpStatus status, String message) {
        this(status, message, List.of());
    }

    public HttpStatus status() {
        return status;
    }

    public List<String> reasons() {
        return reasons;
    }
}

package kr.medicode.external;

import java.util.List;

import org.springframework.http.HttpStatus;

/** 제조사 변경 안내 파일을 받을 수 없을 때(400 형식). problems 에 행별 까닭 */
public class MakerChangeException extends RuntimeException {

    private final HttpStatus status;
    private final transient List<String> problems;

    public MakerChangeException(HttpStatus status, String message, List<String> problems) {
        super(message);
        this.status = status;
        this.problems = problems == null ? List.of() : List.copyOf(problems);
    }

    public HttpStatus status() {
        return status;
    }

    public List<String> problems() {
        return problems;
    }
}

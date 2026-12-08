package kr.medicode.common;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.unit.DataSize;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;

/**
 * 여러 기능에 걸친 오류를 사람이 읽을 말로 돌려준다(12-08 견고성 QA).
 * <ul>
 *   <li>동시에 같은 자료를 고치다 부딪힘: 500 대신 409 와 다시 해 달라는 말. 그 밖의 DB 오류는 그대로(기존 오류 화면).</li>
 *   <li>올린 파일이 한도(application.yml spring.servlet.multipart.max-file-size)를 넘음: 빈 413 대신 한도를 알려 줌.</li>
 * </ul>
 * /api/ 요청은 {"message": …} JSON, 화면 요청은 오류 화면(error/4xx)에 같은 말을 보인다.
 */
@ControllerAdvice
public class ErrorAdvice {

    static final String CLASH = "다른 사람이 같은 자료를 먼저 바꿨습니다. 화면을 새로 고친 뒤 다시 해 주세요.";

    private static final Logger log = LoggerFactory.getLogger(ErrorAdvice.class);

    private final String maxFileSize;

    public ErrorAdvice(org.springframework.core.env.Environment env) {
        this.maxFileSize = env.getProperty("spring.servlet.multipart.max-file-size", "1MB");
    }

    @ExceptionHandler(DataAccessException.class)
    public Object clash(DataAccessException e, HttpServletRequest request) {
        if (!Concurrency.clash(e)) {
            throw e;
        }
        log.warn("동시 수정 충돌 {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMostSpecificCause().getMessage());
        return reply(request, HttpStatus.CONFLICT, CLASH);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Object tooLarge(MaxUploadSizeExceededException e, HttpServletRequest request) {
        long mb = DataSize.parse(maxFileSize).toMegabytes();
        return reply(request, HttpStatus.CONTENT_TOO_LARGE,
                "파일이 너무 큽니다. 한 번에 " + mb + "MB까지 올릴 수 있습니다. 원본 파일이 맞는지 확인해 주세요.");
    }

    private static Object reply(HttpServletRequest request, HttpStatus status, String message) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/api/")) {
            return ResponseEntity.status(status).body(Map.of("message", message));
        }
        ModelAndView mv = new ModelAndView("error/4xx", status);
        mv.addObject("path", path);
        mv.addObject("status", status.value());
        mv.addObject("message", message);
        return mv;
    }
}

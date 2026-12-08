package kr.medicode.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import kr.medicode.check.CheckException;
import kr.medicode.external.MakerChangeException;
import kr.medicode.external.MfdsException;
import kr.medicode.external.MfdsService;
import kr.medicode.external.MfdsViews;
import kr.medicode.item.BidException;
import kr.medicode.link.LinkException;
import kr.medicode.review.HandleException;
import kr.medicode.review.ProposalException;
import kr.medicode.stdcode.StdLoadException;

/**
 * 업무 예외 → API 오류 응답을 한곳에서 만든다. 본문은 언제나 {message} 에 예외별 덧붙임
 * (reasons·problems·precheck·lastSuccessAt)을 더한 모양이다.
 * 화면 컨트롤러는 예외를 직접 잡아 안내 문구(flash)로 돌려보내므로 여기까지 오지 않는다.
 */
@RestControllerAdvice
public class ApiErrors {

    private final MfdsService mfds;

    public ApiErrors(MfdsService mfds) {
        this.mfds = mfds;
    }

    @ExceptionHandler(CheckException.class)
    ResponseEntity<Object> check(CheckException e) {
        return body(e.status(), e.getMessage(), null, null);
    }

    @ExceptionHandler(LinkException.class)
    ResponseEntity<Object> link(LinkException e) {
        return body(e.status(), e.getMessage(), null, null);
    }

    @ExceptionHandler(HandleException.class)
    ResponseEntity<Object> handle(HandleException e) {
        return body(e.status(), e.getMessage(), null, null);
    }

    @ExceptionHandler(StdLoadException.class)
    ResponseEntity<Object> stdLoad(StdLoadException e) {
        return body(e.status(), e.getMessage(), "reasons", e.reasons());
    }

    @ExceptionHandler(BidException.class)
    ResponseEntity<Object> bid(BidException e) {
        return body(e.status(), e.getMessage(), "reasons", e.reasons());
    }

    @ExceptionHandler(MakerChangeException.class)
    ResponseEntity<Object> makerChange(MakerChangeException e) {
        return body(e.status(), e.getMessage(), "problems", e.problems());
    }

    /** 422 승인 전 확인 실패면 precheck 를 함께 준다 */
    @ExceptionHandler(ProposalException.class)
    ResponseEntity<Object> proposal(ProposalException e) {
        return body(e.status(), e.getMessage(), e.precheck() == null ? null : "precheck", e.precheck());
    }

    /** 식약처 API 실패: 502 + 마지막 성공 시각(얼마나 묵은 자료인지) */
    @ExceptionHandler(MfdsException.class)
    ResponseEntity<Object> mfds(MfdsException e) {
        MfdsViews.Fetch last = mfds.status().lastSuccess();
        return body(HttpStatus.BAD_GATEWAY, e.getMessage(), "lastSuccessAt", last == null ? null : last.finishedAt());
    }

    private static ResponseEntity<Object> body(HttpStatus status, String message, String key, Object value) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", message);
        if (key != null) {
            body.put(key, value);
        }
        return ResponseEntity.status(status).body(body);
    }
}

package kr.medicode.review;

import org.springframework.http.HttpStatus;

/**
 * 제안·승인·반려를 할 수 없을 때. 400 입력, 403 본인 제안, 404 없음, 409 대기 제안 있음·이미 결재, 422 승인 전 확인 실패.
 * 422면 precheck 에 확인 결과를 담는다.
 */
public class ProposalException extends RuntimeException {

    private final HttpStatus status;
    private final transient ProposalViews.Precheck precheck;

    public ProposalException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public ProposalException(HttpStatus status, String message, ProposalViews.Precheck precheck) {
        super(message);
        this.status = status;
        this.precheck = precheck;
    }

    public HttpStatus status() {
        return status;
    }

    public ProposalViews.Precheck precheck() {
        return precheck;
    }
}

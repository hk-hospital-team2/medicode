package kr.medicode.external;

/**
 * 바깥 공공 API(식약처 수집 MDC-027, 심평원 급여 조회 MDC-026) 실패. 메시지는 화면·기록에 그대로 쓰므로 인증 키·요청 주소를 넣지 않는다.
 * 원래 예외를 cause 로 달지도 않는다(그 메시지에 키가 든 주소가 들어 있을 수 있다).
 */
public class MfdsException extends RuntimeException {

    public MfdsException(String message) {
        super(message);
    }
}

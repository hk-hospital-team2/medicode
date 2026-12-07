package kr.medicode.external;

/** 식약처 공공데이터포털 API에서 응답 원문을 받아 오는 곳. 시험에서는 가짜 응답을 돌려주는 것으로 바꾼다. */
public interface MfdsSource {

    /** 공급중단 보고 목록(15057899) 한 쪽의 JSON 원문 */
    String supplyPage(int pageNo, int numOfRows);
}

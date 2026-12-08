package kr.medicode.web;

/**
 * 왼쪽 타일 메뉴와 위 안내 띠에 붙는 숫자(통합 주황색 UI). 모두 DB에서 바로 센 값이다.
 *
 * @param openChecks 미처리 검토 대상(대시보드와 같은 기준: 해소 제외, 참고 규칙 제외, CHK-005는 그룹 수)
 * @param items      병합된 원내 품목 수
 * @param pending    승인 대기 연결 변경 제안 수
 * @param notices    올린 입찰 공고 수(시연용 발판 공고 제외)
 * @param bidYear    가장 최근 공고 연도(시연용 제외), 없으면 null
 */
public record NavCounts(int openChecks, int items, int pending, int notices, Integer bidYear) {

    static final NavCounts EMPTY = new NavCounts(0, 0, 0, 0, null);
}

package kr.medicode.link;

import java.time.LocalDate;
import java.util.List;

import kr.medicode.stdcode.CompanyNames;

/** 자동 연결 화면(SCR-06 연결 현황)에 보여 줄 행들. */
public final class LinkViews {

    private LinkViews() {
    }

    /** 지금 연결의 방식별 품목 수 */
    public record MethodCount(String method, long itemCount) {
        public String label() {
            return LinkMethod.labelOf(method);
        }

        public String meaning() {
            try {
                return LinkMethod.valueOf(method).meaning();
            } catch (RuntimeException e) {
                return "";
            }
        }
    }

    /** 화면 위쪽 요약: 현재 판, 연결에 쓴 판, 방식별 수, 아직 연결을 돌리지 않은 품목 수 */
    public record Summary(LocalDate currentBaseDate, List<LocalDate> linkBaseDates, List<MethodCount> counts,
                          long itemCount, long notRun) {
        public long linkedCount() {
            return counts.stream().filter(c -> isLinked(c.method())).mapToLong(MethodCount::itemCount).sum();
        }

        /** 지금 판과 다른 판으로 연결된 품목이 있으면 다시 돌려야 한다 */
        public boolean stale() {
            return currentBaseDate != null && linkBaseDates.stream().anyMatch(d -> !d.equals(currentBaseDate));
        }

        private static boolean isLinked(String m) {
            try {
                return LinkMethod.valueOf(m).linked();
            } catch (RuntimeException e) {
                return false;
            }
        }
    }

    /** '확인 필요'(②-2 업체명 다름·비교 불가) 품목 */
    public record PackCheckRow(Long itemId, String hospCode, String ingredient, String spec, String insCode,
                               String hospCompany, String stdCompanies, String stdNorms, boolean demo) {
        /** 업체명이 달라서인지, 비교할 수 없어서인지 */
        public String reason() {
            if (CompanyNames.normalize(hospCompany) == null) {
                return "비교 불가: 병원 내역서 입찰 후보 1번이 이 코드가 아님";
            }
            if (stdNorms == null || stdNorms.isBlank()) {
                return "비교 불가: 표준코드 파일에 업체명이 없음";
            }
            return "업체명 다름";
        }

        public boolean uncomparable() {
            return !reason().equals("업체명 다름");
        }
    }

    /** '연결 없음' 품목. insCodeRaw 는 가장 늦게 올린 공고 행의 '표준코드' 열 원본 값 */
    public record NoneRow(Long itemId, String hospCode, String ingredient, String spec, String insCode,
                          String insCodeRaw, boolean demo) {
    }
}

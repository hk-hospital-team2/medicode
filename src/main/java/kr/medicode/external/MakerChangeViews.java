package kr.medicode.external;

import java.time.LocalDateTime;
import java.util.List;

/** 제조사 변경 확인(MDC-021, SCR-09)에서 주고받는 값. */
public final class MakerChangeViews {

    private MakerChangeViews() {
    }

    /** 안내 파일 한 행(원본 그대로). rowNo 는 엑셀 행 번호(1부터) */
    public record ParsedRow(int rowNo, String listNo, String insCodeNew, String productNew, String companyNew,
                            String insCodeOld, String productOld, String companyOld) {
    }

    /** 파일 읽기 결과. 머리글을 못 찾으면 rows 가 비고 problems 에 까닭 */
    public record Parsed(List<ParsedRow> rows, List<String> problems) {
    }

    /** EXT-002 올리기 결과: 파일 행 수, 새로 저장, 이미 있음(같은 파일·같은 행), 판정 건수 */
    public record UploadResult(String sourceFile, int total, int inserted, int alreadyIn, int inHospitalList,
                               int inCandidates, int both, List<String> problems) {
    }

    /**
     * EXT-003 한 줄. 판정(병원 목록에 있음·입찰 후보에 있음)은 올릴 때(또는 다시 판정 때) 적은 값,
     * 지금 연결·대기 제안은 볼 때의 값이다.
     */
    public record Row(Long changeId, String sourceFile, int rowNo, String insCodeOld, String productOld,
                      String companyOld, String insCodeNew, String productNew, String companyNew,
                      Boolean inHospitalList, Boolean inCandidates, String hospCodeOld, String hospCodeNew,
                      LocalDateTime loadedAt, Long itemId, String currentCode, Long pendingProposalId) {

        /** 지금 상태: 새 코드로 연결됨 / 제안 대기 / 연결 변경 필요 / 병원 목록에 없음 */
        public String state() {
            if (itemId == null) {
                return "NOT_IN_LIST";
            }
            if (insCodeNew != null && insCodeNew.equals(currentCode)) {
                return "APPLIED";
            }
            return pendingProposalId != null ? "PENDING" : "TODO";
        }

        public String stateLabel() {
            return switch (state()) {
                case "APPLIED" -> "새 코드로 연결됨";
                case "PENDING" -> "제안 대기";
                case "TODO" -> "연결 변경 필요";
                default -> "병원 목록에 없음";
            };
        }
    }

    /** 화면 위 요약: 안내 행 수와 판정·지금 상태 건수 */
    public record Summary(int total, int inHospitalList, int inCandidates, int both, int applied, int pending,
                          int todo) {

        static Summary of(List<Row> rows) {
            int list = 0, cand = 0, both = 0, applied = 0, pending = 0, todo = 0;
            for (Row r : rows) {
                boolean l = Boolean.TRUE.equals(r.inHospitalList()), c = Boolean.TRUE.equals(r.inCandidates());
                list += l ? 1 : 0;
                cand += c ? 1 : 0;
                both += l && c ? 1 : 0;
                switch (r.state()) {
                    case "APPLIED" -> applied++;
                    case "PENDING" -> pending++;
                    case "TODO" -> todo++;
                    default -> { }
                }
            }
            return new Summary(rows.size(), list, cand, both, applied, pending, todo);
        }
    }
}

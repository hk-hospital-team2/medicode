package kr.medicode.item;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.web.util.UriComponentsBuilder;

import kr.medicode.audit.AuditViews;
import kr.medicode.check.CheckViews;
import kr.medicode.link.LinkMethod;

/**
 * 품목 마스터 화면·API(MDC-008, SCR-06, ITEM-001~003)에 보여 주는 값.
 * 품목의 보험코드는 점검 엔진과 같게 정한다: 지금 연결이 있으면(연결 없음 제외) 그 코드, 없으면 병원 내역서 값.
 */
public final class ItemViews {

    private ItemViews() {
    }

    /** 목록 조건. 빈 값은 거르지 않는다. check: 규칙 번호, ANY(검토 대상 있음), NONE(없음). linkMethod: 방식 이름, UNLINKED(아직 연결 안 함) */
    public record ItemFilter(String q, String check, String linkMethod, String bidGroup, boolean exitPrevent) {

        public boolean any() {
            return q != null || check != null || linkMethod != null || bidGroup != null || exitPrevent;
        }

        /** 폼이 보낸 돌아갈 주소가 이 앱의 품목 마스터(/items?...)일 때만 그대로, 아니면 null(다른 곳으로 보내지 않게) */
        public static String back(String ret) {
            return ret != null && ret.matches("/items(\\?[\\w%=&.\\-]*)?") ? ret : null;
        }

        /** 이 조건을 유지한 화면 주소(/items?...). 빈 조건은 빼고, page·id·tab 은 null 이면 뺀다 */
        public String url(Integer page, Long id, String tab) {
            UriComponentsBuilder b = UriComponentsBuilder.fromPath("/items");
            add(b, "q", q);
            add(b, "check", check);
            add(b, "linkMethod", linkMethod);
            add(b, "bidGroup", bidGroup);
            add(b, "exitPrevent", exitPrevent ? "true" : null);
            add(b, "page", page == null || page <= 1 ? null : page);
            add(b, "id", id);
            add(b, "tab", tab == null || "basic".equals(tab) ? null : tab);
            return b.encode().build().toUriString();
        }

        private static void add(UriComponentsBuilder b, String name, Object value) {
            if (value != null) {
                b.queryParam(name, value);
            }
        }
    }

    /** 목록 한 줄. checks = 해소되지 않은 검토 대상의 규칙 번호(쉼표), urgent = 그중 우선 검토가 있는지 */
    public record ItemRow(long itemId, String hospCode, String insCode, String hospInsCode, String ingredient,
                          String spec, String bidGroup, boolean exitPrevent, boolean demo, String linkMethod,
                          String productName, String checks, boolean urgent, String urgentChecks) {

        /** 이 규칙에 우선 검토 건이 있는지(태그 색을 규칙마다 따로) */
        public boolean urgent(String rule) {
            return urgentChecks != null && List.of(urgentChecks.split(",")).contains(rule);
        }

        public String linkLabel() {
            return linkMethod == null ? "연결 전" : LinkMethod.labelOf(linkMethod);
        }

        public List<String> checkList() {
            return checks == null || checks.isBlank() ? List.of() : List.of(checks.split(","));
        }
    }

    /** 목록 한 쪽(100건씩). baseDate = 현재 판 기준일(없으면 null) */
    public record ItemPage(ItemFilter filter, int page, int size, long total, List<ItemRow> rows, LocalDate baseDate,
                           List<String> bidGroups) {

        public int totalPages() {
            return total == 0 ? 0 : (int) ((total + size - 1) / size);
        }

        public boolean hasPrev() {
            return page > 1;
        }

        public boolean hasNext() {
            return page < totalPages();
        }
    }

    /** 병원 쪽 정보(hospital_item + 처음 나온 공고 + 가장 늦은 공고 행의 원본 보험코드·입찰 후보) */
    public record HospitalInfo(long itemId, String hospCode, String hospInsCode, String insCode, String insCodeRaw,
                               String ingredient, String spec, String form, String bidGroup, String company,
                               boolean exitPrevent, boolean demo, int appearCount, String firstNoticeNo,
                               LocalDate firstNoticeDate, String candCodes, LocalDateTime mergedAt) {
    }

    /** 품목의 보험코드에 맞는 현재 판 표준코드 행(심평원 정보). via: P 제품코드 · R 대표코드 · S 포장코드 */
    public record StdInfo(long stdId, String via, String stdCode, String repCode, String productCode, String itemSeq,
                          String productName, String company, String spec, LocalDate cancelDate,
                          LocalDate transferEndDate) {

        public String viaLabel() {
            return switch (via) {
                case "P" -> "제품코드로 맞음";
                case "R" -> "대표코드로 맞음";
                case "S" -> "포장코드로 맞음";
                default -> via;
            };
        }
    }

    /** 연결 한 줄(현재 또는 이전) */
    public record LinkInfo(long linkId, String linkMethod, String insCode, String repCode, String itemSeq,
                           LocalDate baseDate, boolean isCurrent, LocalDateTime createdAt, LocalDateTime retiredAt,
                           Long proposalId) {

        public String label() {
            return LinkMethod.labelOf(linkMethod);
        }

        public String meaning() {
            try {
                return LinkMethod.valueOf(linkMethod).meaning();
            } catch (RuntimeException e) {
                return "";
            }
        }
    }

    /** 이 품목의 검토 대상(점검 결과). notice* 는 식약처 규칙(EXT-001·002)일 때 가장 최근 공지, 그 밖은 null */
    public record CheckInfo(long resultId, String ruleId, String ruleName, String groupKey, String causeValue,
                            String priorityFlag, String runState, String status, String note, LocalDate baseDate,
                            String noticeSource, LocalDate noticeDate, String noticeProduct, String noticeCompany,
                            String noticeReason, Integer noticeCount) {

        public boolean resolved() {
            return "RESOLVED".equals(runState);
        }

        public String flagLabel() {
            return CheckViews.ResultRow.flagLabel(priorityFlag);
        }

        public String stateLabel() {
            return switch (runState) {
                case "NEW" -> "신규";
                case "KEEP" -> "유지";
                case "REOPEN" -> "재발";
                case "RESOLVED" -> "해소";
                default -> runState;
            };
        }

        public String statusLabel() {
            return switch (status) {
                case "OPEN" -> "미처리";
                case "DONE" -> "조치 완료";
                case "EXCEPT" -> "정상(예외)";
                default -> status;
            };
        }
    }

    /** 이 품목의 연결 변경 제안 */
    public record ProposalInfo(long proposalId, String oldInsCode, String newInsCode, String reason, String status,
                               String proposedBy, LocalDateTime proposedAt, String decidedBy, LocalDateTime decidedAt,
                               String rejectReason) {

        public String statusLabel() {
            return switch (status) {
                case "PENDING" -> "승인 대기";
                case "APPROVED" -> "승인";
                case "REJECTED" -> "반려";
                default -> status;
            };
        }
    }

    /** 이 원내코드가 나온 공고 행 */
    public record NoticeInfo(String noticeNo, LocalDate postedDate, String kind, int rowNo, String insCodeRaw,
                             String candCodes, String company, String errorReason) {

        public String kindLabel() {
            return BidNotice.kindLabel(kind);
        }
    }

    /** 상세(ITEM-003): 병원 정보 ↔ 심평원 정보, 현재·이전 연결, 검토 대상, 이력(공고·제안·처리 기록) */
    public record ItemDetail(HospitalInfo item, LocalDate baseDate, List<StdInfo> std, LinkInfo currentLink,
                             List<LinkInfo> pastLinks, List<CheckInfo> checks, List<ProposalInfo> proposals,
                             List<NoticeInfo> notices, List<AuditViews.LogRow> audits) {

        /** 심평원 정보 첫 행(나란히 보기용). 없으면 null */
        public StdInfo firstStd() {
            return std.isEmpty() ? null : std.get(0);
        }

        public long activeChecks() {
            return checks.stream().filter(c -> !c.resolved()).count();
        }

        /** 승인을 기다리는 제안(품목마다 하나). 없으면 null */
        public ProposalInfo pendingProposal() {
            return proposals.stream().filter(p -> "PENDING".equals(p.status())).findFirst().orElse(null);
        }
    }
}

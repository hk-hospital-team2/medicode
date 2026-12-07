package com.medicode.check;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 점검 규칙·결과·실행 기록. */
public final class CheckModels {

    private CheckModels() {
    }

    /** 점검 규칙. level: r(즉시 확인) · a(확인 필요) · n(참고) */
    public record Rule(String id, String name, String desc, String level, boolean problem) {
    }

    public static final List<Rule> RULES = List.of(
        new Rule("LINK", "연결 확인 필요", "포장 표준코드로만 맞고 업체명이 다르거나 비교할 수 없어 자동 연결하지 않음 · 연결 변경 제안으로 처리 (MDC-010)", "a", false),
        new Rule("CHK-001", "코드 형식", "\"표준코드\" 열이 9자리 숫자가 아님 (원료 등은 '코드 대상 아님'으로 처리)", "a", true),
        new Rule("CHK-002", "공식 목록 미등록", "9자리지만 심평원 표준코드에 없음", "r", true),
        new Rule("CHK-003", "허가 취소", "심평원 기준 모든 포장이 취소된 코드 · 공고 전/후 구분", "r", true),
        new Rule("CHK-004", "양도양수 종료", "양도양수로 사용이 끝난 옛 업체 코드 · 후속 코드 제시", "r", true),
        new Rule("CHK-005", "중복 후보", "같은 9자리 코드가 여러 원내코드에 있음 · 그룹 단위 처리", "a", true),
        new Rule("CHK-006", "원내코드 제품 변경", "공고마다 같은 원내코드에 다른 보험코드", "a", true),
        new Rule("CHK-010", "마약 표시", "공식 마약인데 병원 입찰그룹에 마약 표시 없음 (향정은 데이터 없음)", "r", true),
        new Rule("CHK-012", "함량 비교(참고)", "병원 규격 숫자가 공식 규격·제품명에 없음 · 표기 차이 포함", "n", false),
        new Rule("MFDS", "식약처 공급중단·회수", "식약처 공급중단·회수(판매중지) 정보와 대조된 품목", "r", false));

    public static Rule rule(String id) {
        return RULES.stream().filter(r -> r.id().equals(id)).findFirst().orElse(RULES.get(0));
    }

    public static final List<String> STATUSES = List.of("미처리", "조치 완료", "정상(예외)", "코드 대상 아님");

    /** 연결·점검 계산 결과 (품목 1개). */
    public static class ItemLink {
        public String hospCode;
        public Long versionId;
        public String curCode;
        public String codeFormat;
        public String linkType;
        public String linkNote;
        public String productName;
        public String company;
        public String spec;
        public String repCode;
        public String itemCode;
        public String specialMgmt;
        public String cancelDate;
        public boolean cancelBefore;
        public String transferEnd;
        public boolean transferBefore;
        public String succCompany;
        public String succName;
        public String succCode;
        public String succSrc;
        public String succS8;
        public String succRep;
        public int succAlt;
        public boolean succInCand;
        public String strengthFlag;
        public String narcFlag;
    }

    public static class CheckResult {
        public String ruleId;
        public String hospCode;
        public String groupKey;
        public String cause;
        public String priority;
        public boolean active;
        public String status;
        public String memo;
        public String processedBy;
        public LocalDateTime processedAt;
        public Long firstRunId;
        public Long lastRunId;
    }

    public static class CheckRun {
        public Long runId;
        public LocalDateTime runAt;
        public String triggerText;
        public Long versionId;
        public int cntNew;
        public int cntKeep;
        public int cntReopen;
        public int cntResolved;
        public int totalActive;
        public String runBy;
        public LocalDate baseDate;
    }

    public static class RunItem {
        public Long runId;
        public String ruleId;
        public String hospCode;
        public String kind;
        public String ingredient;
        public String productName;
    }

    /** 점검 작업 목록 한 줄 (점검 결과 + 품목 + 연결 정보). */
    public static class WorkRow {
        public String ruleId;
        public String hospCode;
        public String groupKey;
        public String cause;
        public String priority;
        public String status;
        public String memo;
        public String processedBy;
        public LocalDateTime processedAt;
        public String stdCol;
        public String curCode;
        public String ingredient;
        public String spec;
        public String groupName;
        public String productName;
        public String company;
        public String cancelDate;
        public String transferEnd;
        public LocalDate firstNoticeDate;
    }

    /** 품목 마스터 한 줄. */
    public static class MasterRow {
        public String hospCode;
        public String stdCol;
        public String curCode;
        public String ingredient;
        public String spec;
        public String groupName;
        public String toejang;
        public String linkType;
        public String productName;
        public String company;
        public String rules;
        public boolean overridden;
        public String hospProductName;
        public String hospCompany;
        public String candCodes;

        public List<String> ruleList() {
            return rules == null || rules.isBlank() ? new ArrayList<>() : Arrays.asList(rules.split(","));
        }
    }

    public static class RuleStat {
        public String ruleId;
        public int total;
        public int open;
        public int priority;
        public int groups;
        public int openGroups;
    }

    public static class Override {
        public String hospCode;
        public String fromCode;
        public String toCode;
        public Long proposalId;
        public String approvedBy;
        public LocalDateTime approvedAt;
    }
}

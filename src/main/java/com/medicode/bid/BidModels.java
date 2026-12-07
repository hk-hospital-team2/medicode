package com.medicode.bid;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 일산병원 입찰 공고·행·병합 품목. */
public final class BidModels {

    private BidModels() {
    }

    public static class BidNotice {
        public Long noticeId;
        public String postNo;
        public String kind;
        public LocalDate noticeDate;
        public int noticeYear;
        public String fileName;
        public String formType;
        public int rowCount;
        public int newCodes;
        public LocalDateTime uploadedAt;
        public String uploadedBy;
    }

    public static class BidRow {
        public Long rowId;
        public Long noticeId;
        public int rowNo;
        public String hospCode;
        public String stdCol;
        public String ingredient;
        public String spec;
        public String groupName;
        public String toejang;
        public String formClass;
        public String efficacy;
        public String payType;
        public String unit;
        public String productName;
        public String company;
        public String candCodes;
        public String candCompanies;
        // 조회용 (bid_notice 조인)
        public LocalDate noticeDate;
        public String postNo;
        public int noticeYear;
    }

    /** 원내코드 기준으로 병합한 병원 약품. */
    public static class HospItem {
        public String hospCode;
        public int itemYear;
        public String stdCol;
        public String ingredient;
        public String spec;
        public String groupName;
        public String toejang;
        public String formClass;
        public String payType;
        public String productName;
        public String company;
        public String candCodes;
        public String candCompanies;
        public Long firstNoticeId;
        public LocalDate firstNoticeDate;
        public int appearCount;
        /** 시연용 가상 품목 (MDC-028 ⑥: 화면에 '시연용 데이터'로 표시). */
        public boolean demo;
        // 조회용
        public String firstPostNo;
        public String firstKind;

        public List<String> cands() {
            if (candCodes == null || candCodes.isBlank()) {
                return new ArrayList<>();
            }
            return new ArrayList<>(Arrays.asList(candCodes.split(",")));
        }

        /**
         * 병원 쪽 업체명 (I-19 대조 규칙): 수시형은 제약회사 열, 정기형은 입찰 후보 1번의 제품코드가 이 코드일 때 그 입찰선정회사1.
         * 없으면 null (비교 불가).
         */
        public String hospCompany(String code) {
            if (company != null && !company.isBlank()) {
                return company;
            }
            List<String> codes = cands();
            List<String> comps = candCompanies == null || candCompanies.isBlank() ? List.of() : Arrays.asList(candCompanies.split(","));
            if (!codes.isEmpty() && !comps.isEmpty() && codes.get(0).equals(code) && !comps.get(0).isBlank()) {
                return comps.get(0);
            }
            return null;
        }
    }
}

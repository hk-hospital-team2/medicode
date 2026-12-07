package com.medicode.stdcode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 심평원 표준코드 관련 데이터 묶음. */
public final class StdModels {

    private StdModels() {
    }

    /** 표준코드 한 행 (포장 단위). */
    public static class StdRow {
        public Long versionId;
        public String stdCode;
        public String std9;
        public String std8;
        public String repCode;
        public String rep9;
        public String productCode;
        public String itemCode;
        public String productName;
        public String company;
        public String spec;
        public String formType;
        public String packType;
        public String rxType;
        public String ingredientCode;
        public String cancelDate;
        public String transferStart;
        public String transferEnd;
        public String atcCode;
        public String specialMgmt;
    }

    public static class StdVersion {
        public Long versionId;
        public LocalDate baseDate;
        public String fileName;
        public int rowCount;
        public LocalDateTime loadedAt;
        public String loadedBy;
    }

    public static class StdCompare {
        public Long oldVersionId;
        public Long newVersionId;
        public LocalDate oldDate;
        public LocalDate newDate;
        public int cntNew;
        public int cntRemoved;
        public int cntCommon;
        public int cntCancel;
        public int cntTransfer;
        public int cntCompany;
        public int cntAny;
        public int hospAffected;

        public String pct(int n) {
            return cntCommon == 0 ? "-" : String.format("%.2f%%", n * 100.0 / cntCommon);
        }
    }
}

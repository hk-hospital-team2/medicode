package kr.medicode.check;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 정확도 측정(MDC-025)에 쓸 가상 품목 재료를 현재 판에서 고른다. 읽기만 한다. SQL은 mapper/check/AccuracyMapper.xml */
@Mapper
public interface AccuracyMapper {

    /** 제품코드 하나와 그 제품의 이름·규격·업체·특수관리 구분 */
    record Pick(String code, String productName, String spec, String company, String specialClass) {
    }

    /** 코드에 맞는 표준코드 행(via P 제품코드 / R 대표코드 가운데 / S 포장코드 가운데) */
    record CodeRow(String code, String via, String stdCode, String repCode, String productCode, String itemSeq,
                   String company, String companyNorm, String productName, String spec, LocalDate cancelDate,
                   LocalDate transferEndDate, String specialClass) {
    }

    /**
     * kind: NORMAL(사용 중·특수관리 없음·규격에 숫자) / NARCOTIC(마약, 한외 제외) / HANOE(한외마약) / HYANG(향정) /
     * CANCELLED(모든 포장 취소) / TRANSFERRED(모든 포장 기준일까지 양도양수 종료, 취소 없음)
     */
    List<Pick> picks(@Param("versionId") long versionId, @Param("baseDate") LocalDate baseDate, @Param("kind") String kind,
                     @Param("limit") int limit);

    /** 제품코드·대표코드 가운데·포장코드 가운데 어디에든 있는 코드 수 */
    int used(@Param("versionId") long versionId, @Param("code") String code);

    List<CodeRow> rows(@Param("versionId") long versionId, @Param("codes") Collection<String> codes);
}

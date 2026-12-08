package kr.medicode.audit;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 감사 이력·작업 기록 읽기(SCR-10). 읽기만 한다. 쓰기는 AuditMapper(추가만). SQL은 mapper/audit/AuditQueryMapper.xml */
@Mapper
public interface AuditQueryMapper {

    List<AuditViews.LogRow> logs(@Param("f") AuditViews.LogFilter filter, @Param("offset") int offset,
                                 @Param("limit") int limit);

    long countLogs(@Param("f") AuditViews.LogFilter filter);

    /** 이력에 실제로 남아 있는 작업 이름(골라 보기 목록) */
    List<String> actions();

    /** 표준코드 적재·점검 실행·식약처 수집을 시작 시각 늦은 순으로 */
    List<AuditViews.JobRow> jobs(@Param("limit") int limit);
}

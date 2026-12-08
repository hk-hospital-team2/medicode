package kr.medicode.stdcode;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 두 판 비교 집계(MDC-004). SQL은 mapper/stdcode/StdCompareMapper.xml. */
@Mapper
public interface StdCompareMapper {

    int countAdded(@Param("from") long from, @Param("to") long to);

    int countRemoved(@Param("from") long from, @Param("to") long to);

    StdCompareCounts countChanged(@Param("from") long from, @Param("to") long to);

    int countHospitalAffected(@Param("from") long from, @Param("to") long to);

    /** countHospitalAffected 와 같은 기준의 품목 목록(무엇이 바뀌었는지 함께) */
    List<StdAffectedItem> listHospitalAffected(@Param("from") long from, @Param("to") long to);

    int upsert(@Param("from") long from, @Param("to") long to, @Param("added") int added,
               @Param("removed") int removed, @Param("c") StdCompareCounts counts,
               @Param("hospitalAffected") int hospitalAffected);

    Optional<StdCompare> find(@Param("from") long from, @Param("to") long to);

    List<StdCompare> list();

    /** 기준일이 이 판보다 바로 앞인 판(없으면 empty). 적재가 끝난 뒤 자동 비교에 쓴다. */
    Optional<Long> findPreviousVersionId(@Param("versionId") long versionId);

    /** 기준일이 이 판보다 바로 뒤인 판(없으면 empty). 지난 판을 나중에 올렸을 때 뒤 판과도 비교한다(MDC-003 ⑤). */
    Optional<Long> findNextVersionId(@Param("versionId") long versionId);
}

package kr.medicode.link;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import kr.medicode.link.LinkRecords.Match;
import kr.medicode.link.LinkRecords.NewLink;
import kr.medicode.link.LinkRecords.Target;
import kr.medicode.link.LinkRecords.Version;
import kr.medicode.link.LinkViews.MethodCount;
import kr.medicode.link.LinkViews.NoneRow;
import kr.medicode.link.LinkViews.PackCheckRow;

/** 자동 연결(MDC-010). SQL은 mapper/link/LinkMapper.xml. */
@Mapper
public interface LinkMapper {

    /** item_link 쓰기 차례 잡기(V20261208_0900). 트랜잭션이 끝날 때까지 자동 연결·승인 중 하나만 돈다 */
    @Select("SELECT name FROM app_lock WHERE name = 'item_link' FOR UPDATE")
    String lockLinks();

    /** versionId 가 null 이면 현재 판 */
    Optional<Version> findVersion(@Param("versionId") Long versionId);

    List<Target> targets();

    /** ① 제품코드(개정후) = 보험코드 */
    List<Match> productMatches(@Param("versionId") long versionId);

    /** ②-1 대표코드 4~12번째 자리 = 보험코드 */
    List<Match> repMatches(@Param("versionId") long versionId);

    /** ②-2 포장 표준코드 4~12번째 자리 = 보험코드(업체명 함께) */
    List<Match> packMatches(@Param("versionId") long versionId);

    int touch(@Param("ids") List<Long> linkIds, @Param("versionId") long versionId);

    int retire(@Param("ids") List<Long> linkIds);

    int insertLinks(@Param("rows") List<NewLink> rows);

    List<MethodCount> currentCounts();

    List<java.time.LocalDate> linkBaseDates();

    long itemCount();

    long notRunCount();

    List<PackCheckRow> packChecks();

    List<NoneRow> noneItems();
}

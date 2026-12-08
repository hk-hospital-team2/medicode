package kr.medicode.link;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.link.LinkRecords.Match;
import kr.medicode.link.LinkRecords.NewLink;
import kr.medicode.link.LinkRecords.Target;
import kr.medicode.link.LinkRecords.Version;
import kr.medicode.link.LinkViews.NoneRow;
import kr.medicode.link.LinkViews.PackCheckRow;
import kr.medicode.link.LinkViews.Summary;
import kr.medicode.stdcode.CompanyNames;

/**
 * 보험코드 자동 연결(MDC-010, LINK-001). 원내 품목마다 처음 맞는 단계로 연결을 정한다.
 * <ol>
 *   <li>① 보험코드 9자리 = 제품코드(개정후)</li>
 *   <li>②-1 = 대표코드 4~12번째 자리</li>
 *   <li>②-2 = 포장 표준코드 4~12번째 자리. 병원 쪽 업체명(입찰 후보 1번의 제품코드가 이 코드일 때 그 '입찰선정회사1',
 *       수시형은 제약회사)과 표준코드 업체명을 {@link CompanyNames} 로 정리해 한쪽이 다른 쪽을 포함하면 연결.
 *       다르거나 한쪽이 없으면 '확인 필요'(I-19: 실제 일치 137 · 다름 12 · 비교 불가 14)</li>
 *   <li>③ 어디에도 없거나 보험코드가 9자리 숫자가 아니면 '연결 없음'</li>
 * </ol>
 * 승인으로 바뀐 연결(MANUAL)은 건드리지 않는다. 판정이 그대로인 연결은 판만 새로 적고(행이 늘지 않음),
 * 바뀐 연결은 지난 연결로 남긴 뒤(is_current = FALSE) 새 연결을 넣는다.
 */
@Service
public class LinkAutoService {

    private static final int CHUNK = 500;

    private final LinkMapper mapper;
    private final AuditService audit;

    public LinkAutoService(LinkMapper mapper, AuditService audit) {
        this.mapper = mapper;
        this.audit = audit;
    }

    private record Decision(LinkMethod method, String insCode, String repCode, String itemSeq) {
    }

    /** versionId 가 null 이면 현재 판으로 연결한다. */
    @Transactional
    public LinkRunResult run(Long versionId) {
        mapper.lockLinks();   // 먼저 잡아야 아래 읽기가 앞선 승인 결과를 본다
        Version v = mapper.findVersion(versionId).orElseThrow(() -> versionId == null
                ? new LinkException(HttpStatus.CONFLICT, "현재 표준코드 판이 없습니다. 표준코드를 먼저 적재하세요.")
                : new LinkException(HttpStatus.NOT_FOUND, "그런 표준코드 판이 없습니다."));
        long vid = v.versionId();
        Map<Long, Match> product = byItem(mapper.productMatches(vid));
        Map<Long, Match> rep = byItem(mapper.repMatches(vid));
        Map<Long, Match> pack = byItem(mapper.packMatches(vid));

        int[] n = new int[LinkMethod.values().length];
        int mismatch = 0, uncomparable = 0, manual = 0, total = 0;
        List<Long> touch = new ArrayList<>(), retire = new ArrayList<>();
        List<NewLink> inserts = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Target t : mapper.targets()) {
            if (!seen.add(t.itemId())) {               // 지금 연결이 둘 이상이면 가장 새것만 두고 나머지는 지난 연결로
                retire.add(t.currentLinkId());
                continue;
            }
            total++;
            if (LinkMethod.MANUAL.name().equals(t.currentMethod())) {
                manual++;
                continue;
            }
            Decision d = decide(t, product, rep, pack);
            n[d.method().ordinal()]++;
            if (d.method() == LinkMethod.PACK_CHECK) {
                if (uncomparable(t, pack.get(t.itemId()))) {
                    uncomparable++;
                } else {
                    mismatch++;
                }
            }
            if (t.currentLinkId() != null && same(t, d)) {
                touch.add(t.currentLinkId());
            } else {
                if (t.currentLinkId() != null) {
                    retire.add(t.currentLinkId());
                }
                inserts.add(new NewLink(t.itemId(), vid, d.insCode(), d.method().name(), d.repCode(), d.itemSeq()));
            }
        }
        chunks(touch, ids -> mapper.touch(ids, vid));
        chunks(retire, mapper::retire);
        chunks(inserts, mapper::insertLinks);

        LinkRunResult r = new LinkRunResult(vid, v.baseDate(), total, n[LinkMethod.PRODUCT.ordinal()],
                n[LinkMethod.REP.ordinal()], n[LinkMethod.PACK_OK.ordinal()], mismatch, uncomparable,
                n[LinkMethod.NONE.ordinal()], manual, inserts.size(), touch.size());
        audit.record("LINK_AUTO", "STD_VERSION", String.valueOf(vid), "기준일 " + v.baseDate() + " 판으로 " + total
                + "개: ① " + r.product() + ", ②-1 " + r.rep() + ", ②-2 " + r.packOk() + ", 확인 필요 " + r.packCheck()
                + "(업체명 다름 " + mismatch + "·비교 불가 " + uncomparable + "), 연결 없음 " + r.none()
                + ", 승인 연결 그대로 " + manual + " / 바뀜 " + r.changed() + ", 그대로 " + r.unchanged());
        return r;
    }

    /**
     * 판이 바뀐 뒤(이벤트)처럼 다른 트랜잭션이 끝난 다음에 돌릴 때. 따로 커밋·롤백하므로 실패해도 부른 쪽은 그대로다.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public LinkRunResult runAlone(Long versionId) {
        return run(versionId);
    }

    static Decision decide(Target t, Map<Long, Match> product, Map<Long, Match> rep, Map<Long, Match> pack) {
        String ins = t.insCode();
        if (ins == null) {
            return new Decision(LinkMethod.NONE, null, null, null);
        }
        Match m;
        if ((m = product.get(t.itemId())) != null) {
            return new Decision(LinkMethod.PRODUCT, ins, m.repCode(), m.itemSeq());
        }
        if ((m = rep.get(t.itemId())) != null) {
            return new Decision(LinkMethod.REP, ins, m.repCode(), m.itemSeq());
        }
        if ((m = pack.get(t.itemId())) != null) {
            boolean ok = !uncomparable(t, m) && norms(m).stream().anyMatch(s -> CompanyNames.same(t.company(), s));
            return new Decision(ok ? LinkMethod.PACK_OK : LinkMethod.PACK_CHECK, ins, m.repCode(), m.itemSeq());
        }
        return new Decision(LinkMethod.NONE, null, null, null);
    }

    private static boolean uncomparable(Target t, Match m) {
        return CompanyNames.normalize(t.company()) == null || norms(m).isEmpty();
    }

    private static Set<String> norms(Match m) {
        if (m == null || m.companies() == null || m.companies().isBlank()) {
            return Set.of();
        }
        return Arrays.stream(m.companies().split("\\|")).filter(s -> !s.isBlank()).collect(Collectors.toSet());
    }

    private static boolean same(Target t, Decision d) {
        return d.method().name().equals(t.currentMethod()) && Objects.equals(d.insCode(), t.currentInsCode())
                && Objects.equals(d.repCode(), t.currentRepCode()) && Objects.equals(d.itemSeq(), t.currentItemSeq());
    }

    private static Map<Long, Match> byItem(List<Match> rows) {
        return rows.stream().collect(Collectors.toMap(Match::itemId, Function.identity(), (a, b) -> a));
    }

    private static <T> void chunks(List<T> all, Consumer<List<T>> work) {
        for (int i = 0; i < all.size(); i += CHUNK) {
            work.accept(all.subList(i, Math.min(all.size(), i + CHUNK)));
        }
    }

    /** 화면 요약: 방식별 수는 6가지 모두(없으면 0) 정한 순서대로 */
    public Summary summary() {
        Map<String, Long> counts = mapper.currentCounts().stream()
                .collect(Collectors.toMap(LinkViews.MethodCount::method, LinkViews.MethodCount::itemCount));
        return new Summary(mapper.findVersion(null).map(Version::baseDate).orElse(null), mapper.linkBaseDates(),
                LinkMethod.ORDER.stream()
                        .map(m -> new LinkViews.MethodCount(m.name(), counts.getOrDefault(m.name(), 0L)))
                        .toList(),
                mapper.itemCount(), mapper.notRunCount());
    }

    public List<PackCheckRow> packChecks() {
        return mapper.packChecks();
    }

    public List<NoneRow> noneItems() {
        return mapper.noneItems();
    }
}

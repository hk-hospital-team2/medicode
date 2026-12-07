package kr.medicode.item;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;

/**
 * 같은 해 공고들을 원내코드 기준으로 합쳐 원내 품목(hospital_item)을 만든다(MDC-007, BID-004).
 * <ul>
 *   <li>공고는 게시일 순으로 읽는다. 처음 나온 공고와 나온 공고 수를 남긴다.</li>
 *   <li>값이 다르면 게시일이 늦은 공고 값을 쓴다. 다만 그 공고 양식에 없는 값(수시형의 제형·퇴장방지 등, null)은 앞 공고 값을 둔다.
 *       보험코드는 늦은 공고 행의 값 그대로다('없음'이면 비움, 점검 CHK-001이 찾는다).</li>
 *   <li>퇴장방지는 한 번이라도 표시된 공고가 있으면 표시한다.</li>
 *   <li>이미 있는 원내코드는 품목 번호를 그대로 두고 값만 고친다. 다시 병합해도 결과가 같다.</li>
 * </ul>
 * 공고별 값은 bid_item 에 그대로 남아 이력이 된다.
 */
@Service
public class BidMergeService {

    private static final int CHUNK = 500;

    private final BidMapper mapper;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public BidMergeService(BidMapper mapper, AuditService audit, ApplicationEventPublisher events) {
        this.mapper = mapper;
        this.audit = audit;
        this.events = events;
    }

    private static final class Acc {
        String hospCode;
        long firstNoticeId;
        final Set<Long> notices = new LinkedHashSet<>();
        String insCode, company, ingredient, spec, form, bidGroup;
        boolean exitPrevent;

        void take(BidMergeSource s) {
            notices.add(s.noticeId());
            insCode = s.insCode();
            company = s.company();                    // 보험코드와 짝(그 코드의 업체)이라 함께 바꾼다
            ingredient = s.ingredient() != null ? s.ingredient() : ingredient;
            spec = s.spec() != null ? s.spec() : spec;
            form = s.form() != null ? s.form() : form;
            bidGroup = s.bidGroup() != null ? s.bidGroup() : bidGroup;
            exitPrevent |= s.exitPrevent();
        }

        HospitalItemRow row() {
            return new HospitalItemRow(hospCode, firstNoticeId, notices.size(), insCode, ingredient, spec, form, bidGroup,
                    exitPrevent, company);
        }
    }

    @Transactional
    public BidMergeResult merge(int year) {
        int latest = mapper.years().stream().findFirst().orElse(year);
        if (year < latest) {
            throw new BidException(HttpStatus.CONFLICT, year + "년은 지난해 공고라 원내 품목에 병합하지 않습니다(병합하면 "
                    + latest + "년에 빠진 품목이 섞입니다). 연도별 목록 비교(MDC-009)에서 " + latest + "년 목록과 맞춰 보세요.");
        }
        List<BidMergeSource> sources = mapper.mergeSources(year);
        if (sources.isEmpty()) {
            throw new BidException(HttpStatus.BAD_REQUEST, year + "년에 올린 공고(정상 행)가 없습니다. 내역서를 먼저 올려 주세요.");
        }
        Map<String, Acc> items = new LinkedHashMap<>();
        Map<Long, int[]> perNotice = new LinkedHashMap<>();          // 공고 → {행 수, 새 원내코드 수}
        Map<Long, BidMergeSource> noticeInfo = new LinkedHashMap<>();
        for (BidMergeSource s : sources) {
            noticeInfo.putIfAbsent(s.noticeId(), s);
            int[] c = perNotice.computeIfAbsent(s.noticeId(), id -> new int[2]);
            c[0]++;
            Acc a = items.get(s.hospCode());
            if (a == null) {
                a = new Acc();
                a.hospCode = s.hospCode();
                a.firstNoticeId = s.noticeId();
                items.put(s.hospCode(), a);
                c[1]++;
            }
            a.take(s);
        }

        Set<String> existing = new HashSet<>(mapper.hospCodes());
        List<HospitalItemRow> rows = items.values().stream().map(Acc::row).toList();
        for (int i = 0; i < rows.size(); i += CHUNK) {
            mapper.upsertItems(rows.subList(i, Math.min(rows.size(), i + CHUNK)));
        }
        int inserted = (int) rows.stream().filter(r -> !existing.contains(r.hospCode())).count();

        List<BidMergeResult.NoticeMerge> byNotice = new ArrayList<>();
        perNotice.forEach((id, c) -> {
            BidMergeSource n = noticeInfo.get(id);
            byNotice.add(new BidMergeResult.NoticeMerge(n.noticeNo(), n.postedDate(), n.kind(), c[0], c[1], c[0] - c[1]));
        });
        BidMergeResult result = new BidMergeResult(year, rows.size(), inserted, rows.size() - inserted, byNotice);
        audit.record("BID_MERGE", "BID_YEAR", String.valueOf(year), "공고 " + byNotice.size() + "건 → 원내코드 "
                + result.total() + "개(새로 " + inserted + ", 고침 " + result.updated() + ")");
        // 커밋 뒤 자동 연결 → 재점검(현재 판이 있을 때, MDC-020 적재 뒤 자동 재점검)
        events.publishEvent(new ItemsMergedEvent(year, result.total(), inserted, result.updated()));
        return result;
    }

    public int itemCount() {
        return mapper.countHospitalItems();
    }
}

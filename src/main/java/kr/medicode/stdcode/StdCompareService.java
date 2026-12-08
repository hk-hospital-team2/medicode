package kr.medicode.stdcode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;

/**
 * 두 판 비교 집계(MDC-004, STD-005). 기준일이 이른 판을 이전 판으로 놓고 센다.
 * 같은 두 판을 다시 비교하면 결과를 새로 세어 덮어쓴다(병원 영향 수는 그때의 연결 기준이라 바뀔 수 있다).
 */
@Service
public class StdCompareService {

    private final StdCompareMapper mapper;
    private final StdLoadMapper versions;
    private final AuditService audit;

    public StdCompareService(StdCompareMapper mapper, StdLoadMapper versions, AuditService audit) {
        this.mapper = mapper;
        this.versions = versions;
        this.audit = audit;
    }

    /** 화면·API에서 부른다. actor 가 null 이면 로그인한 사람으로 감사 이력을 남긴다. */
    @Transactional
    public StdCompare compare(long aId, long bId, String actor) {
        if (aId == bId) {
            throw new StdLoadException(HttpStatus.BAD_REQUEST, "서로 다른 두 판을 골라 주세요.");
        }
        StdVersion a = completed(aId);
        StdVersion b = completed(bId);
        StdVersion from = a.baseDate().isBefore(b.baseDate()) ? a : b;
        StdVersion to = from == a ? b : a;

        int added = mapper.countAdded(from.versionId(), to.versionId());
        int removed = mapper.countRemoved(from.versionId(), to.versionId());
        StdCompareCounts counts = mapper.countChanged(from.versionId(), to.versionId());
        int affected = mapper.countHospitalAffected(from.versionId(), to.versionId());
        mapper.upsert(from.versionId(), to.versionId(), added, removed, counts, affected);
        StdCompare result = mapper.find(from.versionId(), to.versionId()).orElseThrow();

        String detail = from.baseDate() + " → " + to.baseDate() + ": 바뀐 코드 " + counts.changedTotal()
                + "(" + result.changedRatio() + "%), 신규 " + added + ", 제거 " + removed + ", 병원 영향 " + affected;
        String target = from.versionId() + "-" + to.versionId();
        if (actor == null) {
            audit.record("STD_COMPARE", "STD_COMPARE", target, detail);
        } else {
            audit.recordFor(actor, "STD_COMPARE", "STD_COMPARE", target, detail);
        }
        return result;
    }

    /** 적재가 끝난 판을 바로 앞 기준일 판과 비교한다. 앞 판이 없거나 적재가 안 끝났으면 empty. */
    @Transactional
    public Optional<StdCompare> compareWithPrevious(long versionId, String actor) {
        Optional<Long> prev = mapper.findPreviousVersionId(versionId);
        if (prev.isEmpty() || !"COMPLETED".equals(versions.lastJobStatus(prev.get()).orElse(null))) {
            return Optional.empty();
        }
        return Optional.of(compare(prev.get(), versionId, actor));
    }

    /**
     * 적재가 끝난 판을 바로 뒤 기준일 판과 비교한다. 지난 판(예: 2024-10-14)을 나중에 올려도 해마다 바뀐 데이터이
     * 끊기지 않게 한다(MDC-003 ⑤). 뒤 판이 없거나 적재가 안 끝났거나 이미 비교했으면 empty.
     */
    @Transactional
    public Optional<StdCompare> compareWithNext(long versionId, String actor) {
        Optional<Long> next = mapper.findNextVersionId(versionId);
        if (next.isEmpty() || !"COMPLETED".equals(versions.lastJobStatus(next.get()).orElse(null))
                || mapper.find(versionId, next.get()).isPresent()) {
            return Optional.empty();
        }
        return Optional.of(compare(versionId, next.get(), actor));
    }

    public List<StdCompare> list() {
        return mapper.list();
    }

    /** 비교 한 건의 병원 영향 품목 목록(지금 연결 기준). 없는 비교면 empty. */
    public Optional<Affected> affected(long compareId) {
        return mapper.list().stream().filter(c -> c.compareId() == compareId).findFirst()
                .map(c -> new Affected(c, mapper.listHospitalAffected(c.fromVersionId(), c.toVersionId())));
    }

    /** 판 관리 화면의 "병원 영향 품목" 목록 */
    public record Affected(StdCompare compare, List<StdAffectedItem> items) {
    }

    /**
     * 해마다 바뀐 데이터(MDC-003 ⑤): 적재가 끝난 판을 기준일 순으로 놓고 이웃한 두 판마다 비교 결과를 붙인다.
     * 아직 비교하지 않은 쌍은 compare 가 null.
     */
    public List<StdYearStep> yearSteps(List<StdVersionView> all) {
        List<StdVersionView> done = all.stream().filter(v -> "COMPLETED".equals(v.jobStatus()))
                .sorted(Comparator.comparing(StdVersionView::baseDate)).toList();
        List<StdYearStep> out = new ArrayList<>();
        for (int i = 1; i < done.size(); i++) {
            StdVersionView a = done.get(i - 1);
            StdVersionView b = done.get(i);
            out.add(new StdYearStep(a, b, mapper.find(a.versionId(), b.versionId()).orElse(null)));
        }
        return out;
    }

    private StdVersion completed(long versionId) {
        StdVersion v = versions.findVersion(versionId)
                .orElseThrow(() -> new StdLoadException(HttpStatus.NOT_FOUND, "그런 판이 없습니다."));
        if (!"COMPLETED".equals(versions.lastJobStatus(versionId).orElse(null))) {
            throw new StdLoadException(HttpStatus.CONFLICT, "기준일 " + v.baseDate() + " 판은 적재가 끝나지 않아 비교할 수 없습니다.");
        }
        return v;
    }
}

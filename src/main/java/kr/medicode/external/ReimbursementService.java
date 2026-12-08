package kr.medicode.external;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 급여 여부 조회(MDC-026, ITEM-005). 품목의 지금 보험코드(연결이 있으면 그 코드, 없으면 내역서 값)로 심평원 약가 목록을 한 번 부른다.
 * 성공한 결과는 정한 시간(기본 10분) 동안 다시 쓴다. 실패하면 '확인할 수 없음'과 까닭만 보여 주고 값을 지어내지 않는다.
 */
@Service
public class ReimbursementService {

    /** 조회 결과. ok=false 면 화면에 '확인할 수 없음'과 message 만 */
    public record Result(long itemId, String hospCode, String code, boolean ok, String message, List<HiraClient.PayRow> rows,
                         LocalDateTime checkedAt, boolean cached) {

        public HiraClient.PayRow latest() {
            return rows == null || rows.isEmpty() ? null : rows.get(0);
        }

        /** 화면 요약: 급여 / 삭제 등 심평원이 준 구분, 목록에 없으면 '목록에 없음' */
        public String status() {
            if (!ok) {
                return "확인할 수 없음";
            }
            HiraClient.PayRow r = latest();
            return r == null ? "목록에 없음" : (r.payType() == null || r.payType().isBlank() ? "구분 없음" : r.payType());
        }
    }

    private final ReimbursementMapper mapper;
    private final HiraClient client;
    private final Duration ttl;
    /** 원내 품목 수(수천)보다 넉넉한 상한. 넘으면 비운다 */
    static final int CACHE_MAX = 10_000;
    private final Map<String, Result> cache = new ConcurrentHashMap<>();

    public ReimbursementService(ReimbursementMapper mapper, HiraClient client,
                                @Value("${medicode.hira.cache-minutes:10}") long cacheMinutes) {
        this.mapper = mapper;
        this.client = client;
        this.ttl = Duration.ofMinutes(cacheMinutes);
    }

    /** 품목이 없으면 빈 값 */
    public Optional<Result> lookup(long itemId) {
        return mapper.find(itemId).map(this::lookup);
    }

    private Result lookup(ReimbursementMapper.ItemCode item) {
        String code = item.code();
        if (code == null || !code.matches("\\d{9}")) {
            return fail(item, null, "9자리 보험코드가 없는 품목이라 조회할 수 없습니다(비급여·원료 약품 등).");
        }
        Result hit = cache.get(code);
        if (hit != null && hit.checkedAt().plus(ttl).isAfter(LocalDateTime.now())) {
            return new Result(item.itemId(), item.hospCode(), code, true, hit.message(), hit.rows(), hit.checkedAt(), true);
        }
        try {
            List<HiraClient.PayRow> rows = client.lookup(code);
            Result r = new Result(item.itemId(), item.hospCode(), code, true,
                    rows.isEmpty() ? "심평원 약가 목록에서 이 코드를 찾지 못했습니다(급여 목록에 없거나 삭제된 코드일 수 있음)." : "",
                    List.copyOf(rows), LocalDateTime.now(), false);
            if (cache.size() >= CACHE_MAX) {   // 지난 것을 버리고도 차 있으면 통째로 비운다
                cache.values().removeIf(c -> !c.checkedAt().plus(ttl).isAfter(LocalDateTime.now()));
                if (cache.size() >= CACHE_MAX) {
                    cache.clear();   // ponytail: 통째 비움, 적중률이 문제 되면 Caffeine(LRU)으로
                }
            }
            cache.put(code, r);
            return r;
        } catch (MfdsException e) {
            return fail(item, code, e.getMessage());
        }
    }

    private static Result fail(ReimbursementMapper.ItemCode item, String code, String why) {
        return new Result(item.itemId(), item.hospCode(), code, false, why, List.of(), LocalDateTime.now(), false);
    }
}

package kr.medicode.user;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import kr.medicode.audit.AuditService;

/**
 * 화면에서 바꾸는 설정(SCR-11, SET-001·002, MDC-002 ④). 지금은 로그인 잠금 두 값만 바꿀 수 있다.
 * 값이 DB에 없으면 기본값(5회·10분)을 쓴다. 바꾸면 감사 이력에 이전 값 → 새 값을 남긴다.
 */
@Service
public class SettingService {

    public static final String MAX_FAIL = "login.max_fail";
    public static final String LOCK_MINUTES = "login.lock_minutes";

    /** 바꿀 수 있는 설정: 이름, 기본값, 허용 범위 */
    public record Def(String key, String label, int defaultValue, int min, int max, String unit) {
    }

    public static final List<Def> DEFS = List.of(
            new Def(MAX_FAIL, "로그인 실패 허용 횟수", 5, 3, 10, "회"),
            new Def(LOCK_MINUTES, "잠금 시간", 10, 1, 120, "분"));

    /** 화면에 보일 설정 한 줄 */
    public record Item(Def def, int value, boolean changed, String updatedBy, java.time.LocalDateTime updatedAt) {
    }

    private final SettingMapper mapper;
    private final UserMapper users;
    private final AuditService audit;

    public SettingService(SettingMapper mapper, UserMapper users, AuditService audit) {
        this.mapper = mapper;
        this.users = users;
        this.audit = audit;
    }

    public List<SettingMapper.Account> accounts() {
        return mapper.accounts();
    }

    public List<SettingMapper.Rule> rules() {
        return mapper.rules();
    }

    /** 실패 횟수·잠금을 풀고 감사 이력을 같은 트랜잭션에 남긴다. 없는 계정이면 false */
    @Transactional
    public boolean unlock(String loginId) {
        if (users.findByLoginId(loginId).isEmpty()) {
            return false;
        }
        users.resetFailures(loginId);
        audit.record("ACCOUNT_UNLOCK", "USER", loginId, "실패 횟수·잠금 풀기");
        return true;
    }

    public int maxFailures() {
        return intValue(def(MAX_FAIL));
    }

    public int lockMinutes() {
        return intValue(def(LOCK_MINUTES));
    }

    public List<Item> items() {
        Map<String, SettingMapper.Row> rows = new LinkedHashMap<>();
        mapper.all().forEach(r -> rows.put(r.settingKey(), r));
        return DEFS.stream().map(d -> {
            SettingMapper.Row r = rows.get(d.key());
            int v = parse(d, r == null ? null : r.settingValue());
            return new Item(d, v, r != null, r == null ? null : r.updatedBy(), r == null ? null : r.updatedAt());
        }).toList();
    }

    @Transactional
    public Item update(String key, String value, String login) {
        Def d = DEFS.stream().filter(x -> x.key().equals(key)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "바꿀 수 없는 설정입니다: " + key));
        int v;
        try {
            v = Integer.parseInt(value == null ? "" : value.strip());
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, d.label() + "은(는) 숫자로 넣어 주세요.");
        }
        if (v < d.min() || v > d.max()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    d.label() + "은(는) " + d.min() + "~" + d.max() + d.unit() + " 사이로 넣어 주세요.");
        }
        int before = intValue(d);
        mapper.upsert(key, String.valueOf(v), login);
        audit.record("SETTING_CHANGE", "SETTING", key, d.label() + ": " + before + d.unit() + " → " + v + d.unit());
        return items().stream().filter(i -> i.def().key().equals(key)).findFirst().orElseThrow();
    }

    private int intValue(Def d) {
        return parse(d, mapper.value(d.key()));
    }

    private static int parse(Def d, String s) {
        try {
            int v = Integer.parseInt(s == null ? "" : s.strip());
            return v < d.min() || v > d.max() ? d.defaultValue() : v;
        } catch (NumberFormatException e) {
            return d.defaultValue();
        }
    }

    private static Def def(String key) {
        return DEFS.stream().filter(d -> d.key().equals(key)).findFirst().orElseThrow();
    }
}

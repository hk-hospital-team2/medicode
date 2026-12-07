package com.medicode.stdcode;

import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.check.CheckMapper;
import com.medicode.common.BusinessException;
import com.medicode.common.Texts;
import com.medicode.stdcode.StdModels.StdCompare;
import com.medicode.stdcode.StdModels.StdRow;
import com.medicode.stdcode.StdModels.StdVersion;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * 표준코드 적재 · 두 판 비교 (MDC-003·004). 실제 실행은 Spring Batch 작업(stdLoadJob)의 단계에서 부른다:
 * 적재·비교 단계 → (기준일이 가장 늦은 판이면) 자동 재점검 단계.
 */
@Service
public class StdService {

    private static final Pattern DATE_IN_NAME = Pattern.compile("(20\\d{6})");

    private final StdMapper mapper;
    private final StdCsvLoader loader;
    private final CheckMapper checkMapper;
    private final AuditService audit;

    public StdService(StdMapper mapper, StdCsvLoader loader, CheckMapper checkMapper, AuditService audit) {
        this.mapper = mapper;
        this.loader = loader;
        this.checkMapper = checkMapper;
        this.audit = audit;
    }

    /** 적재 결과. current: 기준일이 가장 늦은 판(점검 기준)인지 */
    public record LoadResult(StdVersion version, boolean current, String message) {
    }

    /** 파일 이름의 yyyyMMdd를 기준일로 쓴다 (예: ..._20260831.csv). */
    public static LocalDate dateFromName(String fileName) {
        Matcher m = DATE_IN_NAME.matcher(fileName == null ? "" : fileName);
        if (!m.find()) {
            return null;
        }
        try {   // uuuu + STRICT: 없는 날짜(예: 20261399)는 null → 기준일을 직접 입력하라고 안내
            return LocalDate.parse(m.group(1), DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(java.time.format.ResolverStyle.STRICT));
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /** 같은 기준일 판이 있으면 지우고 다시 넣는다 (같은 판을 두 번 넣어도 중복 없음, 재실행 가능). */
    public LoadResult loadFile(Path file, String fileName, LocalDate baseDate, AppUser user) {
        if (baseDate == null) {
            throw new BusinessException("기준일을 알 수 없습니다. 파일 이름에 날짜(예: 20260831)가 있거나 기준일을 입력해야 합니다.");
        }
        StdVersion old = mapper.findByDate(baseDate);
        if (old != null) {
            mapper.deleteRows(old.versionId);
            mapper.deleteVersion(old.versionId);
        }
        StdVersion v = new StdVersion();
        v.baseDate = baseDate;
        v.fileName = fileName;
        v.loadedBy = user == null ? "시스템" : user.name;
        mapper.insertVersion(v);
        StdCsvLoader.Stats st;
        try (InputStream in = Files.newInputStream(file)) {
            st = loader.load(in, v.versionId);
        } catch (IOException e) {
            throw new BusinessException("파일을 읽지 못했습니다: " + e.getMessage());
        }
        int rows = st.inserted();
        mapper.updateRowCount(v.versionId, rows);
        v.rowCount = rows;
        String count = "파일 " + st.read() + "행 = 적재 " + rows + " + 건너뜀 " + st.skipped() + " + 중복 " + st.duplicated();
        audit.log(user, "표준코드 적재", "심평원 " + baseDate, fileName + " · " + count);

        StringBuilder msg = new StringBuilder(baseDate + " · " + rows + "행 적재 (" + count + ")");
        StdVersion prev = mapper.previousOf(baseDate);
        if (prev != null) {
            StdCompare c = compare(prev, v);
            msg.append(" · ").append(prev.baseDate).append("판과 비교: 변경 ").append(c.cntAny).append("건, 병원 영향 ").append(c.hospAffected);
        }
        StdVersion current = mapper.current();
        boolean isCurrent = current != null && current.versionId.equals(v.versionId);
        if (!isCurrent && current != null) {
            compare(v, current);
        }
        return new LoadResult(v, isCurrent, msg.toString());
    }

    /** 두 버전 비교 + 병원 품목 중 연결 코드가 바뀐 품목 수. */
    public StdCompare compare(StdVersion oldV, StdVersion newV) {
        StdCompare c = mapper.compareCounts(oldV.versionId, newV.versionId);
        Set<String> changed = new HashSet<>(mapper.changedKeys(oldV.versionId, newV.versionId));
        int affected = 0;
        for (String code : checkMapper.currentCodes()) {
            if (code != null && changed.contains(code)) {
                affected++;
            }
        }
        c.hospAffected = affected;
        mapper.deleteCompare(c);
        mapper.insertCompare(c);
        return c;
    }

    /** 병원 목록이 바뀐 뒤 비교 결과의 병원 영향 숫자를 다시 계산한다. */
    public void refreshLatestCompare() {
        StdVersion cur = mapper.current();
        if (cur == null) {
            return;
        }
        StdVersion prev = mapper.previousOf(cur.baseDate);
        if (prev != null) {
            compare(prev, cur);
        }
    }

    public List<StdVersion> versions() {
        return mapper.versions();
    }

    public StdVersion current() {
        return mapper.current();
    }

    public StdCompare latestCompare() {
        return mapper.latestCompare();
    }

    public List<StdRow> search(String q) {
        StdVersion cur = mapper.current();
        if (cur == null || q == null || q.isBlank()) {
            return List.of();
        }
        return mapper.search(cur.versionId, q.trim(), Texts.likeEscape(q.trim()), 200);
    }
}

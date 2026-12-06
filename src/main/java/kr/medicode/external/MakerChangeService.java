package kr.medicode.external;

import java.io.InputStream;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;
import kr.medicode.external.MakerChangeViews.Parsed;
import kr.medicode.external.MakerChangeViews.ParsedRow;
import kr.medicode.external.MakerChangeViews.Row;
import kr.medicode.external.MakerChangeViews.Summary;
import kr.medicode.external.MakerChangeViews.UploadResult;

/**
 * 제조사 변경 확인(MDC-021, EXT-002·003). 병원이 알린 '변경 전 → 변경 후' 보험코드를 건별로 판정한다.
 * <ul>
 *   <li>병원 목록에 있음: 변경 전 코드가 원내 품목에 있다(바꿔야 할 품목이 있음)</li>
 *   <li>입찰 후보에 있음: 변경 후 코드가 입찰 내역서의 제품코드1~5에 있다(새 업체 제품이 실제 입찰 대상)</li>
 * </ul>
 * 둘 다 맞으면 그 원내 품목은 새 코드로 연결 변경 제안(MDC-012)을 하면 된다. 안내 행은 고치지 않고(원본 불변) 판정 열만 채운다.
 * 같은 파일을 다시 올리면 행은 늘지 않고 판정만 새로 한다.
 */
@Service
public class MakerChangeService {

    private final MakerChangeMapper mapper;
    private final AuditService audit;

    public MakerChangeService(MakerChangeMapper mapper, AuditService audit) {
        this.mapper = mapper;
        this.audit = audit;
    }

    @Transactional
    public UploadResult upload(InputStream in, String fileName) {
        Parsed p = MakerChangeReader.read(in);
        if (p.rows().isEmpty()) {
            throw new MakerChangeException(HttpStatus.BAD_REQUEST, "저장할 안내 행이 없습니다.", p.problems());
        }
        String file = displayName(fileName);
        int inserted = 0;
        for (ParsedRow r : p.rows()) {
            inserted += mapper.insertIgnore(file, r);
        }
        mapper.judge(file);
        Summary s = Summary.of(mapper.list(file));
        UploadResult result = new UploadResult(file, p.rows().size(), inserted, p.rows().size() - inserted,
                s.inHospitalList(), s.inCandidates(), s.both(), p.problems());
        audit.record("MAKER_CHANGE_UPLOAD", "MAKER_CHANGE", file, "안내 " + result.total() + "행(새로 " + inserted
                + ", 이미 있음 " + result.alreadyIn() + ", 건너뜀 " + p.problems().size() + ") / 병원 목록에 있음 "
                + s.inHospitalList() + " · 입찰 후보에 있음 " + s.inCandidates() + " · 둘 다 " + s.both());
        return result;
    }

    /** 원내 품목·입찰 내역이 바뀐 뒤 모든 안내 행을 다시 판정한다. 판정한 행 수 */
    @Transactional
    public int rejudge() {
        int n = mapper.judge(null);
        audit.record("MAKER_CHANGE_JUDGE", "MAKER_CHANGE", "ALL", "안내 " + n + "행 다시 판정");
        return n;
    }

    @Transactional(readOnly = true)
    public List<Row> list(String file) {
        return mapper.list(file == null || file.isBlank() ? null : file);
    }

    @Transactional(readOnly = true)
    public List<String> files() {
        return mapper.files();
    }

    static String displayName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "(이름 없음)";
        }
        String n = fileName.replace('\\', '/');
        String name = n.substring(n.lastIndexOf('/') + 1).strip();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }
}

package kr.medicode.item;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.audit.AuditService;

/**
 * 입찰품목 내역서 올리기(MDC-006, BID-002). 양식을 가리고 행마다 확인해, 공고 한 건과 모든 행을 저장한다.
 * 오류 행도 행 번호·원인과 함께 저장하되 병합에서는 뺀다. 같은 글 번호는 다시 올릴 수 없다(409).
 */
@Service
public class BidUploadService {

    static final Set<String> KINDS = Set.of("REGULAR", "EXIT", "REBID", "ADD");
    private static final Pattern NO_IN_NAME = Pattern.compile("_(\\d{3,10})\\.(xlsx?|csv)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE_IN_NAME = Pattern.compile("(20\\d{2})-(\\d{2})-(\\d{2})");
    private static final int CHUNK = 500;

    /** 파일 이름에서 짐작한 값(없으면 null). */
    public record Guess(String noticeNo, LocalDate postedDate, String kind) {
    }

    private final BidMapper mapper;
    private final AuditService audit;

    public BidUploadService(BidMapper mapper, AuditService audit) {
        this.mapper = mapper;
        this.audit = audit;
    }

    /**
     * 받은 파일 이름(data/README.md 규칙)에서 글 번호·게시일·종류를 짐작한다.
     * 예: 2026_regular_main_11449.xlsx → 11449, 정기 본공고 / 2026-06-05_11658.xlsx → 11658, 2026-06-05, 추가 공고.
     */
    public static Guess guess(String fileName) {
        if (fileName == null) {
            return new Guess(null, null, null);
        }
        String name = fileName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        Matcher no = NO_IN_NAME.matcher(name);
        Matcher date = DATE_IN_NAME.matcher(name);
        LocalDate posted = null;
        if (date.find()) {
            try {
                posted = LocalDate.of(Integer.parseInt(date.group(1)), Integer.parseInt(date.group(2)),
                        Integer.parseInt(date.group(3)));
            } catch (RuntimeException ignored) {
                // 날짜가 아니면 비워 둔다
            }
        }
        String lower = name.toLowerCase();
        String kind = lower.contains("exit") ? "EXIT" : lower.contains("regular") ? "REGULAR" : posted != null ? "ADD" : null;
        return new Guess(no.find() ? no.group(1) : null, posted, kind);
    }

    @Transactional
    public BidUploadResult upload(InputStream in, String fileName, String noticeNo, LocalDate postedDate, String kind) {
        // 파일 종류부터 본다. CSV를 올리면 "글 번호를 넣어 주세요"가 먼저 나와 무엇이 틀렸는지 헷갈렸다(12-07 흐름 점검 U-17)
        if (fileName != null && !fileName.isBlank() && !fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx")
                && !isCsv(fileName)) {
            throw new BidException(HttpStatus.BAD_REQUEST,
                    "입찰품목 내역서 엑셀 파일(.xlsx) 또는 병원 약 목록 CSV(.csv)만 올릴 수 있습니다. 받은 파일을 그대로 올려 주세요.");
        }
        Guess g = guess(fileName);
        String no = blank(noticeNo) ? g.noticeNo() : noticeNo.strip();
        LocalDate posted = postedDate != null ? postedDate : g.postedDate();
        boolean guessedKind = blank(kind);
        String k = guessedKind ? g.kind() : kind.strip();
        if (no == null || !no.matches("\\d{1,10}")) {
            throw new BidException(HttpStatus.BAD_REQUEST, "공고 글 번호(숫자)를 넣어 주세요. 파일 이름에서 찾지 못했습니다.");
        }
        if (posted == null) {
            throw new BidException(HttpStatus.BAD_REQUEST, "공고 게시일을 넣어 주세요. 파일 이름에서 찾지 못했습니다.");
        }
        if (k == null || !KINDS.contains(k)) {
            throw new BidException(HttpStatus.BAD_REQUEST, "공고 종류(정기 본공고·퇴장방지·재입찰·추가)를 골라 주세요.");
        }
        if (mapper.existsNoticeNo(no)) {
            throw new BidException(HttpStatus.CONFLICT, "글 번호 " + no + " 공고는 이미 올렸습니다. 같은 공고는 다시 올릴 수 없습니다.");
        }

        BidSheet sheet = isCsv(fileName) ? BidCsvReader.read(in) : BidExcelReader.read(in);
        if (!sheet.problems().isEmpty()) {
            throw new BidException(HttpStatus.BAD_REQUEST, "입찰품목 내역서 양식이 맞지 않아 저장하지 않았습니다.", sheet.problems());
        }
        // 이름에 날짜만 있는 공고 중 정기형 양식(성분명·입찰그룹명)은 정기 입찰을 다시 하는 재입찰이다. 수시형이면 추가 공고.
        if (guessedKind && "ADD".equals(k) && "REGULAR".equals(sheet.formType())) {
            k = "REBID";
        }
        int normal = (int) sheet.normalCount();
        int errors = (int) sheet.errorCount();
        String name = displayName(fileName);
        try {
            mapper.insertNotice(no, posted, k, sheet.formType(), name, normal, errors, currentLogin());
        } catch (DuplicateKeyException e) {
            // [올리기] 두 번 누르기: 위 확인 뒤 다른 요청이 먼저 넣었다(uk_bid_notice_no). 500 대신 같은 409
            throw new BidException(HttpStatus.CONFLICT, "글 번호 " + no + " 공고는 이미 올렸습니다. 같은 공고는 다시 올릴 수 없습니다.");
        }
        long noticeId = mapper.findNoticeId(no);
        List<BidRow> rows = sheet.rows();
        for (int i = 0; i < rows.size(); i += CHUNK) {
            mapper.insertItems(noticeId, rows.subList(i, Math.min(rows.size(), i + CHUNK)));
        }
        int missing = (int) rows.stream().filter(r -> !r.error() && r.insCode() == null).count();
        audit.record("BID_UPLOAD", "BID_NOTICE", no, "게시일 " + posted + ", " + BidNotice.kindLabel(k) + ", "
                + sheet.formType() + ", 정상 " + normal + "행, 오류 " + errors + "행, 파일 " + name);
        List<BidUploadResult.RowError> errorList = rows.stream().filter(BidRow::error)
                .map(r -> new BidUploadResult.RowError(r.rowNo(), r.hospCode(), r.errorReason())).toList();
        return new BidUploadResult(noticeId, no, posted, k, sheet.formType(), normal, errors, missing, errorList);
    }

    public List<BidNotice> notices(Integer year) {
        return mapper.listNotices(year);
    }

    public List<Integer> years() {
        return mapper.years();
    }

    /** 이름이 .csv 로 끝나면 병원 약 목록 CSV, 그 밖은 입찰 내역서 엑셀로 읽는다. */
    private static boolean isCsv(String fileName) {
        return fileName != null && fileName.strip().toLowerCase().endsWith(".csv");
    }

    private static boolean blank(String v) {
        return v == null || v.isBlank();
    }

    private static String displayName(String fileName) {
        if (blank(fileName)) {
            return "(이름 없음)";
        }
        String n = fileName.replace('\\', '/');
        String name = n.substring(n.lastIndexOf('/') + 1);
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static String currentLogin() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a == null ? null : a.getName();
    }
}

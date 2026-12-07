package com.medicode.sample;

import com.medicode.auth.AppUser;
import com.medicode.bid.BidService;
import com.medicode.common.BusinessException;
import com.medicode.maker.MakerService;
import com.medicode.stdcode.StdService;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 시연용 "샘플 일괄 적재"의 단계별 작업. Spring Batch 작업(sampleLoadJob)이 아래 순서로 부른다:
 * 표준코드 CSV → 입찰 내역서 → 제조사 변경 안내 → 자동 재점검(마지막에 한 번).
 */
@Service
public class SampleDataService {

    private final Path dir;
    private final StdService std;
    private final BidService bids;
    private final MakerService maker;

    public SampleDataService(@Value("${medicode.sample-dir}") String dir, StdService std, BidService bids, MakerService maker) {
        this.dir = Path.of(dir).toAbsolutePath().normalize();
        this.std = std;
        this.bids = bids;
        this.maker = maker;
    }

    public Path dir() {
        return dir;
    }

    /** 폴더에 있는 적재 대상 파일 이름 (화면 안내용). */
    public List<String> files() {
        return paths().stream().map(SampleDataService::name).filter(n -> n.endsWith(".csv") || n.endsWith(".xlsx")).toList();
    }

    /** 1단계: 심평원 표준코드 (기준일이 빠른 판부터). */
    public String loadStdFiles(AppUser user) {
        List<Path> csvs = paths().stream().filter(p -> name(p).contains("표준코드") && name(p).endsWith(".csv"))
            .sorted(Comparator.comparing(p -> String.valueOf(StdService.dateFromName(name(p))))).toList();
        if (csvs.isEmpty()) {
            throw new BusinessException("샘플 폴더에 심평원 표준코드 CSV가 없습니다: " + dir);
        }
        List<String> done = new ArrayList<>();
        for (Path p : csvs) {
            done.add("표준코드 " + std.loadFile(p, name(p), StdService.dateFromName(name(p)), user).version().baseDate);
        }
        return String.join(" · ", done);
    }

    /** 2단계: 일산병원 입찰 내역서 (파일 이름의 공고번호·종류·월일, 월일이 없는 정기·퇴장방지는 4/21 본공고). */
    public String loadNotices(AppUser user) {
        int n = 0;
        for (Path p : paths()) {
            BidService.NameInfo ni = BidService.parseName(name(p));
            if (ni == null || !name(p).endsWith(".xlsx") || name(p).contains("제조사")) {
                continue;
            }
            LocalDate date = ni.date() != null ? ni.date() : LocalDate.of(ni.year(), 4, 21);
            try (InputStream in = Files.newInputStream(p)) {
                bids.upload(in, name(p), ni.postNo(), ni.kind(), date, user, false);
            } catch (IOException e) {
                throw new BusinessException(name(p) + " 읽기 실패: " + e.getMessage());
            }
            n++;
        }
        return "공고 " + n + "건";
    }

    /** 3단계: 제조사 변경 안내. */
    public String loadMaker(AppUser user) {
        for (Path p : paths()) {
            if (name(p).contains("제조사변경") && name(p).endsWith(".xlsx")) {
                try (InputStream in = Files.newInputStream(p)) {
                    return "제조사 변경 " + maker.upload(in, name(p), user) + "건";
                } catch (IOException e) {
                    throw new BusinessException(name(p) + " 읽기 실패: " + e.getMessage());
                }
            }
        }
        return "제조사 변경 파일 없음";
    }

    private List<Path> paths() {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.sorted(Comparator.comparing(SampleDataService::name)).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static String name(Path p) {
        return p.getFileName().toString();
    }
}

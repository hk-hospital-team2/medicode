package kr.medicode.link;

import java.io.IOException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.stdcode.StdCsvFormat;

/**
 * 공급중단(EXT-001) 품목의 대체 후보 안내. 병원 약제부 실무의 대체약 추천 순서(동일 성분·제형·함량 → 동일 성분·제형 → …)
 * 중 앞의 둘을 심평원 일반명코드(주성분코드 9자리: 주성분 일련번호 4 · 함량 2 · 투여경로 1 · 제형 2)로 찾는다.
 * <ol>
 *   <li>1순위 '성분·함량·제형 같음': 일반명코드 9자리가 같은 다른 제품</li>
 *   <li>2순위 '함량 다름': 주성분 일련번호·투여경로·제형이 같고 함량만 다른 제품</li>
 * </ol>
 * 같은 품목기준코드(같은 제품의 다른 포장)는 빼고, 취소·양도양수 종료된 코드도 뺀다. 원내에서 이미 쓰는 제품,
 * 대체 후보도 공급중단 공지에 있는 제품(2차 수급 불안)을 표시한다. 보여 주기만 하고 연결을 바꾸지 않는다(판정은 사람이).
 */
@Service
@Transactional(readOnly = true)
public class AlternativeService {

    /** 한 화면에 보여 줄 후보 수 */
    static final int LIMIT = 30;

    private static final int GNL = StdCsvFormat.HEADER.indexOf("일반명코드(성분명코드)");

    /** 대체 후보 한 줄. tier 1 = 성분·함량·제형 같음, 2 = 함량 다름 */
    public record Alternative(int tier, String productName, String company, String productCode, String stdCode,
                              String spec, String gnlCode, boolean sameCompany, boolean inHospital,
                              boolean supplyStopped) {

        public String tierLabel() {
            return tier == 1 ? "성분·함량·제형 같음" : "함량 다름";
        }
    }

    /** 품목 하나의 결과. gnlCode 가 null 이면 message 에 까닭 */
    public record Result(AlternativeMapper.Item item, String gnlCode, String ownProduct, String ownCompany,
                         List<Alternative> alternatives, int total, String message) {
    }

    private final AlternativeMapper mapper;

    public AlternativeService(AlternativeMapper mapper) {
        this.mapper = mapper;
    }

    /** 품목이 없으면 빈 값 */
    public Optional<Result> of(long itemId) {
        return mapper.item(itemId).map(this::find);
    }

    private Result find(AlternativeMapper.Item item) {
        Long v = mapper.currentVersionId();
        if (v == null) {
            return new Result(item, null, null, null, List.of(), 0, "현재 표준코드 판이 없습니다.");
        }
        if (item.code() == null || item.code().isBlank()) {
            return new Result(item, null, null, null, List.of(), 0, "이 품목은 보험코드가 없어 성분을 알 수 없습니다.");
        }
        List<AlternativeMapper.Row> own = mapper.ownRows(v, item.code());
        AlternativeMapper.Row source = own.stream().filter(r -> gnl(r.rawLine()) != null).findFirst().orElse(null);
        if (source == null) {
            return new Result(item, null, null, null, List.of(), 0,
                    "현재 판에서 보험코드 " + item.code() + "의 일반명코드를 찾지 못했습니다. 표준코드 검색으로 직접 찾아 주세요.");
        }
        String gnl = gnl(source.rawLine());
        Set<String> ownSeqs = new HashSet<>();
        own.forEach(r -> ownSeqs.add(r.itemSeq() != null ? r.itemSeq() : r.stdCode()));

        // 함량 두 자리는 아무 글자(_)로: 1순위·2순위를 한 번에 가져온다
        String pattern = "%" + gnl.substring(0, 4) + "__" + gnl.substring(6) + "%";
        Map<String, AlternativeMapper.Row> byProduct = new LinkedHashMap<>();
        Map<String, String> gnlOf = new LinkedHashMap<>();
        for (AlternativeMapper.Row r : mapper.byRawPattern(v, pattern)) {
            String g = gnl(r.rawLine());
            String key = r.itemSeq() != null ? r.itemSeq() : r.stdCode();
            if (g == null || !sameIngredientForm(g, gnl) || ownSeqs.contains(key)) {
                continue;
            }
            // 제품 하나에 포장이 여럿이면 제품코드가 있는 것 하나만
            AlternativeMapper.Row prev = byProduct.get(key);
            if (prev == null || (prev.productCode() == null && r.productCode() != null)) {
                byProduct.put(key, r);
                gnlOf.put(key, g);
            }
        }
        Set<String> seqs = byProduct.keySet();
        Set<String> used = seqs.isEmpty() ? Set.of() : new HashSet<>(mapper.usedSeqs(seqs));
        Set<String> stopped = seqs.isEmpty() ? Set.of() : new HashSet<>(mapper.supplyStoppedSeqs(seqs));
        List<Alternative> all = byProduct.entrySet().stream().map(e -> {
            AlternativeMapper.Row r = e.getValue();
            String g = gnlOf.get(e.getKey());
            return new Alternative(g.equals(gnl) ? 1 : 2, r.productName(), r.company(), r.productCode(), r.stdCode(),
                    r.spec(), g, r.companyNorm() != null && r.companyNorm().equals(source.companyNorm()),
                    used.contains(e.getKey()), stopped.contains(e.getKey()));
        }).sorted(Comparator.comparingInt(Alternative::tier)
                .thenComparing(Alternative::supplyStopped)
                .thenComparing(a -> !a.inHospital())
                .thenComparing(Alternative::productName)).toList();
        return new Result(item, gnl, source.productName(), source.company(),
                all.stream().limit(LIMIT).toList(), all.size(), null);
    }

    /** 일반명코드 9자리 둘이 주성분 일련번호(1~4)·투여경로·제형(7~9)이 같은지(함량 5~6은 상관없음) */
    static boolean sameIngredientForm(String a, String b) {
        return a.regionMatches(0, b, 0, 4) && a.regionMatches(6, b, 6, 3);
    }

    /** 원본 CSV 줄에서 일반명코드(9자리). 형식이 다르거나 비었으면 null */
    static String gnl(String rawLine) {
        if (rawLine == null) {
            return null;
        }
        try (CSVParser p = CSVParser.parse(rawLine, CSVFormat.DEFAULT)) {
            List<CSVRecord> records = p.getRecords();
            if (records.isEmpty() || records.get(0).size() != StdCsvFormat.HEADER.size()) {
                return null;
            }
            String g = records.get(0).get(GNL).strip();
            return g.length() == 9 ? g : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}

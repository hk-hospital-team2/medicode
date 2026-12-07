package com.medicode.maker;

import com.medicode.audit.AuditService;
import com.medicode.auth.AppUser;
import com.medicode.bid.BidMapper;
import com.medicode.bid.BidModels.HospItem;
import com.medicode.common.BusinessException;
import com.medicode.common.Texts;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 제조사 변경 안내 대조 (MDC-021): 변경 전 코드가 병원 목록 "표준코드" 열에 있는지,
 * 변경 후 코드가 입찰 후보 칸에 있는지 확인한다.
 * 안내 양식: NO · 제형분류 · 급여구분 · [변경 후] 보험코드·약품명·제약회사 · [변경 전] 보험코드·약품명·제약회사
 */
@Service
public class MakerService {

    private final MakerMapper mapper;
    private final BidMapper bids;
    private final AuditService audit;

    public MakerService(MakerMapper mapper, BidMapper bids, AuditService audit) {
        this.mapper = mapper;
        this.bids = bids;
        this.audit = audit;
    }

    public static class MakerChange {
        public Long id;
        public String seqNo;
        public String formClass;
        public String payType;
        public String afterCode;
        public String afterName;
        public String afterCompany;
        public String beforeCode;
        public String beforeName;
        public String beforeCompany;
        public String fileName;
        public LocalDateTime uploadedAt;
        // 대조 결과
        public boolean beforeInList;
        public boolean afterInCand;
    }

    @Mapper
    public interface MakerMapper {
        @Delete("DELETE FROM maker_change")
        void clear();

        @Insert("INSERT INTO maker_change (seq_no, form_class, pay_type, after_code, after_name, after_company, before_code, "
            + "before_name, before_company, file_name) VALUES (#{seqNo}, #{formClass}, #{payType}, #{afterCode}, #{afterName}, "
            + "#{afterCompany}, #{beforeCode}, #{beforeName}, #{beforeCompany}, #{fileName})")
        void insert(MakerChange m);

        @Select("SELECT * FROM maker_change ORDER BY id")
        List<MakerChange> all();

        @Select("SELECT COUNT(*) FROM maker_change")
        int count();
    }

    @Transactional
    public int upload(InputStream in, String fileName, AppUser user) throws IOException {
        int n = 0;
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet s = wb.getSheetAt(0);
            mapper.clear();
            for (Row r : s) {
                String no = text(r.getCell(0));
                if (!no.matches("\\d+") || r.getLastCellNum() < 9) {
                    continue;
                }
                MakerChange m = new MakerChange();
                m.seqNo = no;
                m.formClass = text(r.getCell(1));
                m.payType = text(r.getCell(2));
                m.afterCode = text(r.getCell(3));
                m.afterName = Texts.cut(text(r.getCell(4)), 300);
                m.afterCompany = Texts.cut(text(r.getCell(5)), 200);
                m.beforeCode = text(r.getCell(6));
                m.beforeName = Texts.cut(text(r.getCell(7)), 300);
                m.beforeCompany = Texts.cut(text(r.getCell(8)), 200);
                m.fileName = fileName;
                mapper.insert(m);
                n++;
            }
        }
        if (n == 0) {
            throw new BusinessException("제조사 변경 행을 찾지 못했습니다. 안내 양식(NO·제형·급여·변경 후 3칸·변경 전 3칸)을 확인하세요.");
        }
        audit.log(user, "제조사 변경 적재", fileName, n + "건");
        return n;
    }

    public List<MakerChange> list() {
        Set<String> inList = new HashSet<>();
        Set<String> cands = new HashSet<>();
        for (HospItem h : bids.items()) {
            inList.add(Texts.clean(h.stdCol));
            cands.addAll(h.cands());
        }
        List<MakerChange> all = mapper.all();
        for (MakerChange m : all) {
            m.beforeInList = inList.contains(m.beforeCode);
            m.afterInCand = cands.contains(m.afterCode);
        }
        return all;
    }

    public int count() {
        return mapper.count();
    }

    private static String text(Cell c) {
        if (c == null) {
            return "";
        }
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (t == CellType.NUMERIC) {
            String v = new BigDecimal(c.getNumericCellValue()).stripTrailingZeros().toPlainString();
            return v.length() == 8 ? "0" + v : v;
        }
        if (t == CellType.STRING) {
            return Texts.clean(c.getStringCellValue());
        }
        return "";
    }
}

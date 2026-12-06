package kr.medicode.external;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import kr.medicode.external.MakerChangeViews.ParsedRow;
import kr.medicode.external.MakerChangeViews.Row;

/** 제조사 변경 확인(MDC-021). SQL은 mapper/external/MakerChangeMapper.xml. */
@Mapper
public interface MakerChangeMapper {

    /** 같은 파일·같은 행은 다시 넣지 않는다(UK). 넣었으면 1 */
    int insertIgnore(@Param("file") String file, @Param("r") ParsedRow row);

    int judge(@Param("file") String file);

    List<Row> list(@Param("file") String file);

    List<String> files();
}

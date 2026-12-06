package kr.medicode.stdcode;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.batch.infrastructure.item.support.AbstractItemCountingItemStreamItemReader;

/**
 * 표준코드 CSV를 한 줄씩 읽는다(cp949). 31만 행을 한 번에 메모리에 올리지 않는다.
 * 읽은 줄 수를 작업 기록에 남기므로, 중간에 실패한 작업을 다시 실행하면 이어서 읽는다.
 */
public class StdCsvLineReader extends AbstractItemCountingItemStreamItemReader<StdCsvLine> {

    static final Charset CP949 = Charset.forName("MS949");   // cp949(Windows 한글)

    private final Path file;
    private BufferedReader in;
    private long lineNo;

    public StdCsvLineReader(Path file) {
        this.file = file;
        setName("stdCsvLineReader");
    }

    @Override
    protected void doOpen() throws Exception {
        // 깨진 글자가 있어도 작업을 멈추지 않고 대체 문자로 읽는다(머리글은 서비스가 엄격하게 확인함)
        in = new BufferedReader(new InputStreamReader(Files.newInputStream(file), CP949));
        in.readLine();   // 머리글(서비스가 미리 확인함)
        lineNo = 1;
    }

    @Override
    protected StdCsvLine doRead() throws Exception {
        String line = in.readLine();
        if (line == null) {
            return null;
        }
        lineNo++;
        return new StdCsvLine(lineNo, line);
    }

    @Override
    protected void doClose() throws Exception {
        if (in != null) {
            in.close();
            in = null;
        }
    }
}

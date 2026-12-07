package kr.medicode.external;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 공공데이터포털 식품의약품안전처_의약품 생산수입공급중단정보(15057899) 호출(RestClient).
 * 인증키는 .env 의 PUBLIC_API_KEY. 키가 없으면 호출하지 않고, 어떤 오류 메시지에도 주소(키 포함)를 싣지 않는다.
 */
@Component
public class MfdsHttpSource implements MfdsSource {

    static final String SUPPLY_URL =
            "https://apis.data.go.kr/1471000/MdcinPrdctnIncmeSuplyService2/getMdcinPrdctnIncmeSuplyList"
                    + "?serviceKey={key}&type=json&pageNo={page}&numOfRows={rows}";

    private final RestClient client = RestClient.create();
    private final String serviceKey;

    public MfdsHttpSource(@Value("${public-api.service-key:}") String serviceKey) {
        this.serviceKey = serviceKey == null ? "" : serviceKey.trim();
    }

    public boolean keyConfigured() {
        return !serviceKey.isEmpty();
    }

    @Override
    public String supplyPage(int pageNo, int numOfRows) {
        if (!keyConfigured()) {
            throw new MfdsException(HttpStatus.SERVICE_UNAVAILABLE,
                    "공공데이터포털 인증키(.env 의 PUBLIC_API_KEY)가 없어 식약처 수집을 할 수 없습니다.");
        }
        // 포털의 'Encoding 키'(%가 들어 있음)를 붙여 넣어도 이중 인코딩되지 않게 한 번 풀어 둔다.
        String key = serviceKey.contains("%") ? URLDecoder.decode(serviceKey, StandardCharsets.UTF_8) : serviceKey;
        try {
            String body = client.get().uri(SUPPLY_URL, key, pageNo, numOfRows).retrieve().body(String.class);
            if (body == null || body.isBlank()) {
                throw new MfdsException(HttpStatus.BAD_GATEWAY, "식약처가 빈 응답을 보냈습니다.");
            }
            return body;
        } catch (RestClientException e) {
            throw new MfdsException(HttpStatus.BAD_GATEWAY, "식약처 서버에 연결하지 못했거나 오류 응답을 받았습니다.");
        }
    }
}

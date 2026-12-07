package com.medicode.mfds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 식약처 공급중단·회수 API 설정 (application.yml의 medicode.mfds).
 * 요청 주소와 응답 항목 이름은 공공데이터포털 상세 페이지 기준으로 맞춘다.
 */
@Component
@ConfigurationProperties(prefix = "medicode.mfds")
public class MfdsProperties {

    private String serviceKey = "";
    private String cron = "0 0 6 * * *";
    private List<Endpoint> endpoints = new ArrayList<>();

    public static class Endpoint {
        private String kind;
        private String url = "";
        private String listPath = "body.items";
        /** 대조 순서: item-seq(품목기준코드) · std-code(표준코드) · name(제품명+업체명)을 쉼표로 */
        private String matchOrder = "item-seq,std-code,name";
        private Map<String, String> fields = new HashMap<>();

        public String getMatchOrder() { return matchOrder; }
        public void setMatchOrder(String matchOrder) { this.matchOrder = matchOrder; }

        public String getKind() { return kind; }
        public void setKind(String kind) { this.kind = kind; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getListPath() { return listPath; }
        public void setListPath(String listPath) { this.listPath = listPath; }
        public Map<String, String> getFields() { return fields; }
        public void setFields(Map<String, String> fields) { this.fields = fields; }
    }

    public String getServiceKey() { return serviceKey; }
    public void setServiceKey(String serviceKey) { this.serviceKey = serviceKey; }
    public String getCron() { return cron; }
    public void setCron(String cron) { this.cron = cron; }
    public List<Endpoint> getEndpoints() { return endpoints; }
    public void setEndpoints(List<Endpoint> endpoints) { this.endpoints = endpoints; }

    public boolean hasKey() {
        return serviceKey != null && !serviceKey.isBlank() && !serviceKey.startsWith("YOUR_");
    }
}

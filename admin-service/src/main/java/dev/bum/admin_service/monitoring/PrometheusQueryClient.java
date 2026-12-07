package dev.bum.admin_service.monitoring;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PrometheusQueryClient {

    private final PrometheusFeignClient prometheus;

    public Double querySingleValue(String promql) {

        JsonNode response = prometheus.query(promql);

        if (response == null || !"success".equals(response.path("status").asText())) {
            return null;
        }

        JsonNode result = response.path("data").path("result");
        if (!result.isArray() || result.isEmpty()) {
            return null;
        }

        JsonNode value = result.get(0).path("value");
        if (!value.isArray() || value.size() < 2) {
            return null;
        }

        return parseDouble(value.get(1).asText());
    }

    public List<FailureMetricDetailResponse> queryDetails(String promql) {

        JsonNode response = prometheus.query(promql);

        if (response == null || !"success".equals(response.path("status").asText())) {
            return List.of();
        }

        JsonNode result = response.path("data").path("result");
        if (!result.isArray() || result.isEmpty()) {
            return List.of();
        }

        List<FailureMetricDetailResponse> details = new ArrayList<>();
        for (JsonNode item : result) {
            Map<String, String> labels = labelsOf(item.path("metric"));
            JsonNode value = item.path("value");
            Double numericValue = value.isArray() && value.size() >= 2
                    ? parseDouble(value.get(1).asText())
                    : null;

            details.add(FailureMetricDetailResponse.builder()
                    .name(serviceNameOf(labels))
                    .job(labels.get("job"))
                    .instance(labels.get("instance"))
                    .value(numericValue)
                    .labels(labels)
                    .build());
        }
        return details;
    }

    private Double parseDouble(String textValue) {

        try {
            return Double.parseDouble(textValue);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Map<String, String> labelsOf(JsonNode metric) {

        Map<String, String> labels = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = metric.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            labels.put(field.getKey(), field.getValue().asText());
        }
        return labels;
    }

    private String serviceNameOf(Map<String, String> labels) {

        String application = labels.get("application");
        if (application != null && !application.isBlank()) {
            return application;
        }

        String job = labels.get("job");
        if (job != null && !job.isBlank()) {
            return job;
        }

        return labels.getOrDefault("instance", "unknown");
    }
}

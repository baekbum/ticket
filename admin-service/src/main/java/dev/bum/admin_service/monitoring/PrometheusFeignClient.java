package dev.bum.admin_service.monitoring;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "prometheus-client", url = "${app.monitoring.prometheus-url:http://localhost:9090}")
public interface PrometheusFeignClient {

    @GetMapping("/api/v1/query")
    JsonNode query(@RequestParam("query") String promql);
}

package com.example.trading.common.api;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    @GetMapping("/internal/ready")
    public Map<String, String> ready() {
        return Map.of("status", "ready");
    }
}

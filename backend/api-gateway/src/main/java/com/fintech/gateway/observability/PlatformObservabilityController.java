package com.fintech.gateway.observability;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/platform/observability")
public class PlatformObservabilityController {

    private final PlatformObservabilityService service;

    public PlatformObservabilityController(
            PlatformObservabilityService service) {

        this.service = service;
    }

    @GetMapping
    public Mono<PlatformObservabilityResponse> getSnapshot() {
        return service.getSnapshot();
    }
}

package com.fintech.gateway.observability;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record PlatformObservabilityResponse(
        Instant checkedAt,
        SourceStatus sourceStatus,
        Map<String, MetricQueryResult> metrics) {

    public PlatformObservabilityResponse {
        metrics = Map.copyOf(metrics);
    }

    public enum SourceStatus {
        AVAILABLE,
        DEGRADED,
        UNAVAILABLE
    }

    public record MetricQueryResult(
            boolean available,
            List<MetricSample> samples) {

        public MetricQueryResult {
            samples = List.copyOf(samples);
        }
    }

    public record MetricSample(
            Map<String, String> labels,
            Instant sampledAt,
            double value) {

        public MetricSample {
            labels = Map.copyOf(labels);
        }
    }
}

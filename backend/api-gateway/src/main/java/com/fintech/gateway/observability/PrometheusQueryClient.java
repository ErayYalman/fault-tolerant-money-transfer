package com.fintech.gateway.observability;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.fintech.gateway.observability.PlatformObservabilityResponse.MetricQueryResult;
import com.fintech.gateway.observability.PlatformObservabilityResponse.MetricSample;

import reactor.core.publisher.Mono;

@Component
public class PrometheusQueryClient {

    private static final Duration REQUEST_TIMEOUT =
            Duration.ofSeconds(3);

    private final WebClient webClient;

    public PrometheusQueryClient(
            @Value("${app.observability.prometheus.base-url:http://localhost:9090}")
            String baseUrl) {

        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public Mono<MetricQueryResult> query(String expression) {

        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/query")
                        .queryParam("query", "{expression}")
                        .build(expression))
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(PrometheusApiResponse.class)
                .timeout(REQUEST_TIMEOUT)
                .map(this::mapResponse)
                .onErrorReturn(
                        new MetricQueryResult(false, List.of()));
    }

    private MetricQueryResult mapResponse(
            PrometheusApiResponse response) {

        if (!"success".equals(response.status())
                || response.data() == null
                || response.data().result() == null) {

            return new MetricQueryResult(false, List.of());
        }

        List<MetricSample> samples = response.data()
                .result()
                .stream()
                .map(this::mapSample)
                .filter(Objects::nonNull)
                .toList();

        return new MetricQueryResult(true, samples);
    }

    private MetricSample mapSample(PrometheusSample sample) {

        if (sample.metric() == null
                || sample.value() == null
                || sample.value().size() < 2) {

            return null;
        }

        try {
            double timestamp = Double.parseDouble(
                    String.valueOf(sample.value().get(0)));

            double value = Double.parseDouble(
                    String.valueOf(sample.value().get(1)));

            if (!Double.isFinite(timestamp)
                    || !Double.isFinite(value)) {

                return null;
            }

            Instant sampledAt = Instant.ofEpochMilli(
                    Math.round(timestamp * 1000.0));

            return new MetricSample(
                    sample.metric(),
                    sampledAt,
                    value);

        } catch (RuntimeException exception) {
            return null;
        }
    }

    public record PrometheusApiResponse(
            String status,
            PrometheusData data) {
    }

    public record PrometheusData(
            String resultType,
            List<PrometheusSample> result) {
    }

    public record PrometheusSample(
            Map<String, String> metric,
            List<Object> value) {
    }
}
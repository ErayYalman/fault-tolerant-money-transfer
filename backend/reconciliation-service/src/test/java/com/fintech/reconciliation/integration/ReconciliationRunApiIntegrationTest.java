package com.fintech.reconciliation.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.reconciliation.application.service.ReconciliationAnalysisService;
import com.fintech.reconciliation.domain.model.AnomalyFeatures;
import com.fintech.reconciliation.domain.model.AnomalyScoreRecord;
import com.fintech.reconciliation.domain.model.AnomalyTransferDetails;
import com.fintech.reconciliation.domain.model.BankCode;
import com.fintech.reconciliation.domain.model.DiscrepancyCode;
import com.fintech.reconciliation.domain.model.ReconciliationAnalysisResult;
import com.fintech.reconciliation.domain.model.ReconciliationDiscrepancy;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ReconciliationTestSecurityConfiguration.class)
class ReconciliationRunApiIntegrationTest {

        @SuppressWarnings("resource")
        @Container
        static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                        .withDatabaseName("reconciliation_run_api_test_db")
                        .withUsername("reconciliation_run_api_test_user")
                        .withPassword("reconciliation_run_api_test_password");

        @DynamicPropertySource
        static void configureDataSource(DynamicPropertyRegistry registry) {
                registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
                registry.add("spring.datasource.username", POSTGRES::getUsername);
                registry.add("spring.datasource.password", POSTGRES::getPassword);
        }

        @LocalServerPort
        private int port;

        @Autowired
        private TestRestTemplate restTemplate;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private ObjectMapper objectMapper;

        @MockitoBean
        private ReconciliationAnalysisService analysisService;

        @BeforeEach
        void cleanDatabase() {
                jdbcTemplate.update("DELETE FROM anomaly_scores");
                jdbcTemplate.update("DELETE FROM reconciliation_discrepancies");
                jdbcTemplate.update("DELETE FROM reconciliation_runs");
        }

        @Test
        void shouldPersistCompletedRunAndReturnItsDetails() throws Exception {
                UUID transferId = UUID.randomUUID();
                UUID correlationId = UUID.randomUUID();

                ReconciliationDiscrepancy discrepancy = new ReconciliationDiscrepancy(
                                transferId,
                                correlationId,
                                DiscrepancyCode.MISSING_CREDIT,
                                Map.of(
                                                "reason",
                                                "Completed debit has no credit or reversal.",
                                                "transferStatus",
                                                "COMPLETED"));

                when(analysisService.analyze(
                                any(Instant.class),
                                any(Instant.class)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                4,
                                                List.of(discrepancy)));

                ResponseEntity<String> response = postRun("2026-10-20");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

                JsonNode runResponse = objectMapper.readTree(response.getBody());
                UUID runId = UUID.fromString(runResponse.path("runId").asText());

                assertThat(runResponse.path("status").asText())
                                .isEqualTo("COMPLETED");
                assertThat(runResponse.path("runType").asText())
                                .isEqualTo("MANUAL");
                assertThat(runResponse.path("transfersChecked").asInt())
                                .isEqualTo(4);
                assertThat(runResponse.path("discrepanciesFound").asInt())
                                .isEqualTo(1);
                assertThat(runResponse.path("discrepancies").size())
                                .isEqualTo(1);
                assertThat(runResponse.at("/discrepancies/0/ruleCode").asText())
                                .isEqualTo("MISSING_CREDIT");
                assertThat(runResponse.path("anomalyScores")).isEmpty();

                String status = jdbcTemplate.queryForObject(
                                "SELECT status FROM reconciliation_runs WHERE id = ?",
                                String.class,
                                runId);

                Integer discrepancyCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM reconciliation_discrepancies WHERE run_id = ?",
                                Integer.class,
                                runId);

                assertThat(status).isEqualTo("COMPLETED");
                assertThat(discrepancyCount).isEqualTo(1);

                HttpHeaders detailHeaders = new HttpHeaders();
                detailHeaders.setBearerAuth("operations-test-token");

                ResponseEntity<String> detailsResponse = restTemplate.exchange(
                                baseUrl() + "/api/v1/reconciliation/runs/" + runId,
                                HttpMethod.GET,
                                new HttpEntity<>(detailHeaders),
                                String.class);

                assertThat(detailsResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

                JsonNode details = objectMapper.readTree(detailsResponse.getBody());
                assertThat(details.path("runId").asText()).isEqualTo(runId.toString());
                assertThat(details.at("/anomalySummary/scoredCount").asLong())
                                .isZero();
        }

        @Test
        void shouldMarkRunFailedWhenAnalysisFails() throws Exception {
                doThrow(new IllegalStateException("Remote service unavailable"))
                                .when(analysisService)
                                .analyze(any(Instant.class), any(Instant.class));

                ResponseEntity<String> response = postRun("2026-10-19");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_GATEWAY);

                JsonNode error = objectMapper.readTree(response.getBody());
                UUID runId = UUID.fromString(error.path("runId").asText());

                String status = jdbcTemplate.queryForObject(
                                "SELECT status FROM reconciliation_runs WHERE id = ?",
                                String.class,
                                runId);

                String errorMessage = jdbcTemplate.queryForObject(
                                "SELECT error_message FROM reconciliation_runs WHERE id = ?",
                                String.class,
                                runId);

                assertThat(status).isEqualTo("FAILED");
                assertThat(errorMessage).contains("Remote service unavailable");
        }

        @Test
        void shouldReturnNotFoundForUnknownRun() {
                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth("operations-test-token");

                ResponseEntity<String> response = restTemplate.exchange(
                                baseUrl() + "/api/v1/reconciliation/runs/" + UUID.randomUUID(),
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void shouldExposeOpenApiDocumentToAuthenticatedOperationsUser()
                        throws Exception {

                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth("operations-test-token");

                ResponseEntity<String> response = restTemplate.exchange(
                                baseUrl() + "/v3/api-docs",
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode openApi = objectMapper.readTree(response.getBody());

                assertThat(openApi.path("paths")
                                .has("/api/v1/reconciliation/run"))
                                .isTrue();

                assertThat(openApi.path("paths")
                                .has("/api/v1/reconciliation/runs/{id}"))
                                .isTrue();

                assertThat(openApi.path("paths")
                                .has("/api/v1/reconciliation/runs"))
                                .isTrue();

                assertThat(openApi.path("paths")
                                .has("/api/v1/reconciliation/reports/summary"))
                                .isTrue();

                assertThat(openApi.path("paths")
                                .has("/api/v1/reconciliation/reports/anomalies"))
                                .isTrue();

                assertThat(openApi.at(
                                "/components/schemas/ReconciliationRunDetailsResponse/properties")
                                .has("anomalyScores"))
                                .isTrue();

                assertThat(openApi.at(
                                "/components/schemas/ReconciliationRunsPageResponse/properties")
                                .has("content"))
                                .isTrue();

                assertThat(openApi.at(
                                "/components/securitySchemes/bearerAuth/type").asText())
                                .isEqualTo("http");

                assertThat(openApi.at(
                                "/components/securitySchemes/bearerAuth/scheme").asText())
                                .isEqualTo("bearer");
        }

        @Test
        void shouldRejectOpenApiDocumentRequestWithoutBearerToken() {

                ResponseEntity<String> response = restTemplate.getForEntity(
                                baseUrl() + "/v3/api-docs",
                                String.class);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void shouldRejectManualRunWithoutBearerToken() {
                ResponseEntity<String> response = postRun(
                                "2026-10-20",
                                null);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void shouldRejectCustomerFromManualReconciliation() {
                ResponseEntity<String> response = postRun(
                                "2026-10-20",
                                "customer-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void shouldRejectOperationsRoleFromAnotherClient() {
                ResponseEntity<String> response = postRun(
                                "2026-10-20",
                                "foreign-operations-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void shouldAllowAdminToAccessReconciliationRunEndpoint() {
                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth("admin-test-token");

                ResponseEntity<String> response = restTemplate.exchange(
                                baseUrl() + "/api/v1/reconciliation/runs/" + UUID.randomUUID(),
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);

                // 404 means authentication and authorization succeeded,
                // but the requested run does not exist.
                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void shouldListAllRunsWithinInclusiveDateRangeWithPagination()
                        throws Exception {

                when(analysisService.analyze(
                                any(Instant.class),
                                any(Instant.class)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                1,
                                                List.of()));

                assertThat(postRun("2026-10-18").getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                assertThat(postRun("2026-10-19").getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                assertThat(postRun("2026-10-19").getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                ResponseEntity<String> firstPageResponse = getRuns(
                                "2026-10-18",
                                "2026-10-20",
                                0,
                                2,
                                "operations-test-token");

                assertThat(firstPageResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode firstPage = objectMapper.readTree(
                                firstPageResponse.getBody());

                assertThat(firstPage.path("totalElements").asLong())
                                .isEqualTo(3);

                assertThat(firstPage.path("totalPages").asInt())
                                .isEqualTo(2);

                assertThat(firstPage.path("page").asInt())
                                .isZero();

                assertThat(firstPage.path("size").asInt())
                                .isEqualTo(2);

                JsonNode firstContent = firstPage.path("content");

                assertThat(firstContent).hasSize(2);

                // Aynı iş gününde yapılan iki manuel koşu kaybolmamalı.
                assertThat(firstContent.get(0).path("businessDate").asText())
                                .isEqualTo("2026-10-19");

                assertThat(firstContent.get(1).path("businessDate").asText())
                                .isEqualTo("2026-10-19");

                assertThat(firstContent.get(0).path("runType").asText())
                                .isEqualTo("MANUAL");

                assertThat(firstContent.get(0).path("status").asText())
                                .isEqualTo("COMPLETED");

                ResponseEntity<String> secondPageResponse = getRuns(
                                "2026-10-18",
                                "2026-10-20",
                                1,
                                2,
                                "operations-test-token");

                assertThat(secondPageResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode secondPage = objectMapper.readTree(
                                secondPageResponse.getBody());

                assertThat(secondPage.path("content")).hasSize(1);

                assertThat(secondPage.at("/content/0/businessDate").asText())
                                .isEqualTo("2026-10-18");

                assertThat(secondPage.at("/content/0/runId").asText())
                                .isNotEqualTo(
                                                firstContent.get(0).path("runId").asText());

                // Tarih filtresinin iki ucu da dahil edilmeli.
                ResponseEntity<String> singleDayResponse = getRuns(
                                "2026-10-19",
                                "2026-10-19",
                                0,
                                10,
                                "operations-test-token");

                JsonNode singleDay = objectMapper.readTree(
                                singleDayResponse.getBody());

                assertThat(singleDay.path("totalElements").asLong())
                                .isEqualTo(2);
        }

        @Test
        void shouldRejectInvalidReconciliationRunDateRange() {

                ResponseEntity<String> response = getRuns(
                                "2026-10-20",
                                "2026-10-19",
                                0,
                                20,
                                "operations-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldRejectReconciliationRunListWithoutBearerToken() {

                ResponseEntity<String> response = getRuns(
                                "2026-10-01",
                                "2026-10-31",
                                0,
                                20,
                                null);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void shouldRejectCustomerFromReconciliationRunList() {

                ResponseEntity<String> response = getRuns(
                                "2026-10-01",
                                "2026-10-31",
                                0,
                                20,
                                "customer-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void shouldAggregateOnlyLatestCompletedRunForEachBusinessDate()
                        throws Exception {

                AnomalyScoreRecord firstScore = new AnomalyScoreRecord(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                0.92,
                                "iforest-synthetic-v2",
                                true,
                                Instant.parse("2026-10-20T00:00:00Z"));

                AnomalyScoreRecord secondScore = new AnomalyScoreRecord(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                0.15,
                                "iforest-synthetic-v2",
                                false,
                                Instant.parse("2026-10-20T00:00:00Z"));

                when(analysisService.analyze(
                                any(Instant.class),
                                any(Instant.class)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                3,
                                                List.of(),
                                                List.of(firstScore)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                7,
                                                List.of(),
                                                List.of(secondScore)))
                                .thenThrow(new IllegalStateException(
                                                "Remote service unavailable"));

                ResponseEntity<String> firstRunResponse = postRun("2026-10-20");

                assertThat(firstRunResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                UUID firstRunId = UUID.fromString(
                                objectMapper.readTree(firstRunResponse.getBody())
                                                .path("runId").asText());

                // Ensure the second successful run is unambiguously newer.
                jdbcTemplate.update(
                                """
                                UPDATE reconciliation_runs
                                SET started_at = TIMESTAMPTZ '2026-10-20 00:00:00+00'
                                WHERE id = ?
                                """,
                                firstRunId);

                ResponseEntity<String> secondRunResponse = postRun("2026-10-20");

                assertThat(secondRunResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                UUID secondRunId = UUID.fromString(
                                objectMapper.readTree(secondRunResponse.getBody())
                                                .path("runId").asText());

                // A later failed run must not replace the latest completed run.
                ResponseEntity<String> failedSameDayResponse = postRun("2026-10-20");

                assertThat(failedSameDayResponse.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_GATEWAY);

                // A day with only a failed run must not appear in the summary.
                ResponseEntity<String> failedOnlyResponse = postRun("2026-10-19");

                assertThat(failedOnlyResponse.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_GATEWAY);

                ResponseEntity<String> summaryResponse = getDailySummary(
                                "2026-10-18",
                                "2026-10-20",
                                "operations-test-token");

                assertThat(summaryResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode summary = objectMapper.readTree(summaryResponse.getBody());

                assertThat(summary.path("completedDays").asInt()).isEqualTo(1);
                assertThat(summary.path("transfersChecked").asLong()).isEqualTo(7);
                assertThat(summary.path("discrepanciesFound").asLong()).isZero();
                assertThat(summary.path("anomaliesFound").asLong()).isZero();

                assertThat(summary.path("daily").size()).isEqualTo(1);

                JsonNode daily = summary.path("daily").get(0);

                assertThat(daily.path("runId").asText())
                                .isEqualTo(secondRunId.toString());

                assertThat(daily.path("businessDate").asText())
                                .isEqualTo("2026-10-20");

                assertThat(daily.path("transfersChecked").asInt())
                                .isEqualTo(7);

                assertThat(daily.path("anomaliesFound").asInt())
                                .isZero();

                assertThat(daily.path("anomalyScoringStatus").asText())
                                .isEqualTo("COMPLETED");

                assertThat(summary.path("incompleteAnomalyScoringDays").asInt())
                                .isZero();
        }

        @Test
        void shouldRejectDailySummaryWithInvalidDateRange() {

                ResponseEntity<String> response = getDailySummary(
                                "2026-10-20",
                                "2026-10-19",
                                "operations-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldRejectDailySummaryWithoutBearerToken() {

                ResponseEntity<String> response = getDailySummary(
                                "2026-10-01",
                                "2026-10-31",
                                null);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void shouldRejectCustomerFromDailySummary() {

                ResponseEntity<String> response = getDailySummary(
                                "2026-10-01",
                                "2026-10-31",
                                "customer-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void shouldListScoresOnlyFromLatestCompletedRunPerBusinessDate()
                        throws Exception {

                UUID oldTransferId = UUID.randomUUID();
                UUID latestAnomalyTransferId = UUID.randomUUID();
                UUID latestNormalTransferId = UUID.randomUUID();
                UUID previousDateTransferId = UUID.randomUUID();

                AnomalyScoreRecord oldScore = new AnomalyScoreRecord(
                                oldTransferId,
                                UUID.randomUUID(),
                                0.99,
                                "iforest-test-v1",
                                true,
                                Instant.parse("2026-10-20T04:00:00Z"));

                AnomalyScoreRecord latestAnomalyScore = new AnomalyScoreRecord(
                                latestAnomalyTransferId,
                                UUID.randomUUID(),
                                0.88,
                                "iforest-test-v1",
                                true,
                                Instant.parse("2026-10-20T03:00:00Z"));

                AnomalyScoreRecord latestNormalScore = new AnomalyScoreRecord(
                                latestNormalTransferId,
                                UUID.randomUUID(),
                                0.10,
                                "iforest-test-v1",
                                false,
                                Instant.parse("2026-10-20T02:00:00Z"));

                AnomalyScoreRecord previousDateScore = new AnomalyScoreRecord(
                                previousDateTransferId,
                                UUID.randomUUID(),
                                0.91,
                                "iforest-test-v1",
                                true,
                                Instant.parse("2026-10-19T03:00:00Z"));

                when(analysisService.analyze(
                                any(Instant.class),
                                any(Instant.class)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                1,
                                                List.of(),
                                                List.of(oldScore)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                2,
                                                List.of(),
                                                List.of(latestAnomalyScore, latestNormalScore)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                1,
                                                List.of(),
                                                List.of(previousDateScore)));

                // İlk başarılı çalıştırma.
                ResponseEntity<String> firstRunResponse = postRun("2026-10-20");

                assertThat(firstRunResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                UUID firstRunId = UUID.fromString(
                                objectMapper.readTree(firstRunResponse.getBody())
                                                .path("runId").asText());

                // İlk çalıştırmayı kesin olarak daha eski yap.
                jdbcTemplate.update(
                                """
                                UPDATE reconciliation_runs
                                SET started_at = TIMESTAMPTZ '2026-10-20 00:00:00+00'
                                WHERE id = ?
                                """,
                                firstRunId);

                // Aynı günün ikinci, daha yeni başarılı çalıştırması.
                ResponseEntity<String> secondRunResponse = postRun("2026-10-20");

                assertThat(secondRunResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                UUID secondRunId = UUID.fromString(
                                objectMapper.readTree(secondRunResponse.getBody())
                                                .path("runId").asText());

                // Önceki günün başarılı çalıştırması.
                ResponseEntity<String> previousDateResponse = postRun("2026-10-19");

                assertThat(previousDateResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                UUID previousDateRunId = UUID.fromString(
                                objectMapper.readTree(previousDateResponse.getBody())
                                                .path("runId").asText());

                // Yalnızca anomalileri getir ve sayfalandır.
                ResponseEntity<String> firstPageResponse = getAnomalies(
                                "2026-10-19",
                                "2026-10-20",
                                0,
                                1,
                                true,
                                "operations-test-token");

                assertThat(firstPageResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode firstPage = objectMapper.readTree(
                                firstPageResponse.getBody());

                assertThat(firstPage.path("isAnomaly").asBoolean()).isTrue();
                assertThat(firstPage.path("totalElements").asLong()).isEqualTo(2);
                assertThat(firstPage.path("totalPages").asInt()).isEqualTo(2);
                assertThat(firstPage.path("content")).hasSize(1);

                JsonNode firstContent = firstPage.path("content").get(0);

                assertThat(firstContent.path("runId").asText())
                                .isEqualTo(secondRunId.toString());

                assertThat(firstContent.path("businessDate").asText())
                                .isEqualTo("2026-10-20");

                assertThat(firstContent.path("transferId").asText())
                                .isEqualTo(latestAnomalyTransferId.toString());

                assertThat(firstContent.path("anomalyScore").asDouble())
                                .isEqualTo(0.88);

                assertThat(firstContent.path("isAnomaly").asBoolean()).isTrue();

                // İkinci sayfa önceki iş gününün anomalisi olmalı.
                ResponseEntity<String> secondPageResponse = getAnomalies(
                                "2026-10-19",
                                "2026-10-20",
                                1,
                                1,
                                true,
                                "operations-test-token");

                assertThat(secondPageResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode secondPage = objectMapper.readTree(
                                secondPageResponse.getBody());

                assertThat(secondPage.path("content")).hasSize(1);

                assertThat(secondPage.at("/content/0/runId").asText())
                                .isEqualTo(previousDateRunId.toString());

                assertThat(secondPage.at("/content/0/businessDate").asText())
                                .isEqualTo("2026-10-19");

                // Normal kayıt filtresi.
                ResponseEntity<String> normalResponse = getAnomalies(
                                "2026-10-19",
                                "2026-10-20",
                                0,
                                20,
                                false,
                                "operations-test-token");

                assertThat(normalResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode normalPage = objectMapper.readTree(normalResponse.getBody());

                assertThat(normalPage.path("isAnomaly").asBoolean()).isFalse();
                assertThat(normalPage.path("totalElements").asLong()).isEqualTo(1);
                assertThat(normalPage.at("/content/0/runId").asText())
                                .isEqualTo(secondRunId.toString());

                assertThat(normalPage.at("/content/0/transferId").asText())
                                .isEqualTo(latestNormalTransferId.toString());

                // Filtre olmadan tüm kayıtlar: eski çalıştırmanın skoru bulunmamalı.
                ResponseEntity<String> allResponse = getAnomalies(
                                "2026-10-19",
                                "2026-10-20",
                                0,
                                20,
                                null,
                                "operations-test-token");

                assertThat(allResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode allScores = objectMapper.readTree(allResponse.getBody());

                assertThat(allScores.path("totalElements").asLong()).isEqualTo(3);

                assertThat(allScores.path("content").findValuesAsText("runId"))
                                .contains(secondRunId.toString(), previousDateRunId.toString())
                                .doesNotContain(firstRunId.toString());

                assertThat(allScores.path("content").findValuesAsText("transferId"))
                                .doesNotContain(oldTransferId.toString());
        }

        @Test
        void shouldRejectAnomalyReportWithInvalidDateRange() {

                ResponseEntity<String> response = getAnomalies(
                                "2026-10-20",
                                "2026-10-19",
                                0,
                                20,
                                null,
                                "operations-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldRejectAnomalyReportWithInvalidPagination() {

                ResponseEntity<String> response = getAnomalies(
                                "2026-10-01",
                                "2026-10-31",
                                0,
                                101,
                                null,
                                "operations-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldRejectAnomalyReportWithoutBearerToken() {

                ResponseEntity<String> response = getAnomalies(
                                "2026-10-01",
                                "2026-10-31",
                                0,
                                20,
                                null,
                                null);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void shouldRejectCustomerFromAnomalyReport() {

                ResponseEntity<String> response = getAnomalies(
                                "2026-10-01",
                                "2026-10-31",
                                0,
                                20,
                                null,
                                "customer-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        private ResponseEntity<String> postRun(String businessDate) {
                return postRun(businessDate, "operations-test-token");
        }

        private ResponseEntity<String> postRun(
                        String businessDate,
                        String token) {

                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);

                if (token != null) {
                        headers.setBearerAuth(token);
                }

                String body = """
                                {
                                  "businessDate": "%s"
                                }
                                """.formatted(businessDate);

                return restTemplate.postForEntity(
                                baseUrl() + "/api/v1/reconciliation/run",
                                new HttpEntity<>(body, headers),
                                String.class);
        }

        private ResponseEntity<String> getRuns(
                        String fromDate,
                        String toDate,
                        int page,
                        int size,
                        String token) {

                HttpHeaders headers = new HttpHeaders();

                if (token != null) {
                        headers.setBearerAuth(token);
                }

                String url = baseUrl()
                                + "/api/v1/reconciliation/runs"
                                + "?fromDate=" + fromDate
                                + "&toDate=" + toDate
                                + "&page=" + page
                                + "&size=" + size;

                return restTemplate.exchange(
                                url,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        private ResponseEntity<String> getDailySummary(
                        String fromDate,
                        String toDate,
                        String token) {

                HttpHeaders headers = new HttpHeaders();

                if (token != null) {
                        headers.setBearerAuth(token);
                }

                String url = baseUrl()
                                + "/api/v1/reconciliation/reports/summary"
                                + "?fromDate=" + fromDate
                                + "&toDate=" + toDate;

                return restTemplate.exchange(
                                url,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        private ResponseEntity<String> getAnomalies(
                        String fromDate,
                        String toDate,
                        int page,
                        int size,
                        Boolean isAnomaly,
                        String token) {

                HttpHeaders headers = new HttpHeaders();

                if (token != null) {
                        headers.setBearerAuth(token);
                }

                String url = baseUrl()
                                + "/api/v1/reconciliation/reports/anomalies"
                                + "?fromDate=" + fromDate
                                + "&toDate=" + toDate
                                + "&page=" + page
                                + "&size=" + size;

                if (isAnomaly != null) {
                        url += "&isAnomaly=" + isAnomaly;
                }

                return restTemplate.exchange(
                                url,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        private String baseUrl() {
                return "http://localhost:" + port;
        }

        @Test
        void shouldPersistAnomalyScoresAndUpdateRunSummary() throws Exception {
                UUID transfer1 = UUID.randomUUID();
                UUID transfer2 = UUID.randomUUID();
                UUID correlation1 = UUID.randomUUID();
                UUID correlation2 = UUID.randomUUID();

                Instant firstScoredAt =
                                Instant.parse("2026-10-20T03:00:00Z");

                Instant secondScoredAt =
                                Instant.parse("2026-10-20T03:01:00Z");

                List<AnomalyScoreRecord> scores = List.of(
                                new AnomalyScoreRecord(
                                                transfer1,
                                                correlation1,
                                                0.91,
                                                "iforest-test-v1",
                                                true,
                                                firstScoredAt,
                                                null,
                                                null,
                                                0.70),
                                new AnomalyScoreRecord(
                                                transfer2,
                                                correlation2,
                                                0.12,
                                                "iforest-test-v1",
                                                false,
                                                secondScoredAt,
                                                null,
                                                null,
                                                0.70));

                when(analysisService.analyze(
                                any(Instant.class),
                                any(Instant.class)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                2,
                                                List.of(),
                                                scores));

                ResponseEntity<String> response = postRun("2026-10-20");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

                JsonNode result = objectMapper.readTree(response.getBody());
                UUID runId = UUID.fromString(result.path("runId").asText());

                assertThat(result.path("anomaliesFound").asInt()).isEqualTo(1);
                assertThat(result.at("/anomalySummary/scoredCount").asLong()).isEqualTo(2);
                assertThat(result.at("/anomalySummary/anomalyCount").asLong()).isEqualTo(1);

                JsonNode anomalyScores = result.path("anomalyScores");

                assertThat(anomalyScores).hasSize(2);

                // İlk transfer: anomali olarak işaretlenmiş.
                assertThat(anomalyScores.get(0).path("transferId").asText())
                                .isEqualTo(transfer1.toString());

                assertThat(anomalyScores.get(0).path("correlationId").asText())
                                .isEqualTo(correlation1.toString());

                assertThat(anomalyScores.get(0).path("anomalyScore").asDouble())
                                .isEqualTo(0.91);

                assertThat(anomalyScores.get(0).path("modelVersion").asText())
                                .isEqualTo("iforest-test-v1");

                assertThat(anomalyScores.get(0).path("isAnomaly").asBoolean())
                                .isTrue();

                assertThat(anomalyScores.get(0).path("anomalyScoreThreshold").asDouble())
                                .isEqualTo(0.70);

                assertThat(anomalyScores.get(0).path("scoredAt").asText())
                                .isEqualTo(firstScoredAt.toString());

                // İkinci transfer: anomali olarak işaretlenmemiş.
                assertThat(anomalyScores.get(1).path("transferId").asText())
                                .isEqualTo(transfer2.toString());

                assertThat(anomalyScores.get(1).path("anomalyScore").asDouble())
                                .isEqualTo(0.12);

                assertThat(anomalyScores.get(1).path("isAnomaly").asBoolean())
                                .isFalse();

                Integer savedScores = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM anomaly_scores WHERE run_id = ?",
                                Integer.class,
                                runId);

                Integer savedAnomalies = jdbcTemplate.queryForObject(
                                """
                                                SELECT COUNT(*)
                                                FROM anomaly_scores
                                                WHERE run_id = ? AND is_anomaly = TRUE
                                                """,
                                Integer.class,
                                runId);

                assertThat(savedScores).isEqualTo(2);
                assertThat(savedAnomalies).isEqualTo(1);

                Double persistedThreshold = jdbcTemplate.queryForObject(
                                """
                                                SELECT anomaly_score_threshold
                                                FROM anomaly_scores
                                                WHERE run_id = ? AND transfer_id = ?
                                                """,
                                Double.class,
                                runId,
                                transfer1);

                assertThat(persistedThreshold).isEqualTo(0.70);

                HttpHeaders detailHeaders = new HttpHeaders();
                detailHeaders.setBearerAuth("operations-test-token");

                ResponseEntity<String> detailsResponse = restTemplate.exchange(
                                baseUrl() + "/api/v1/reconciliation/runs/" + runId,
                                HttpMethod.GET,
                                new HttpEntity<>(detailHeaders),
                                String.class);

                assertThat(detailsResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode details = objectMapper.readTree(detailsResponse.getBody());

                assertThat(details.path("anomalyScores")).hasSize(2);

                assertThat(details.at("/anomalySummary/scoredCount").asLong())
                                .isEqualTo(2);

                assertThat(details.at("/anomalySummary/anomalyCount").asLong())
                                .isEqualTo(1);

                assertThat(details.at("/anomalyScores/0/anomalyScoreThreshold").asDouble())
                                .isEqualTo(0.70);
        }

        @Test
        void shouldReturnTransferDetailsAndFeaturesInHistoricalAnomalyReport()
                        throws Exception {

                UUID transferId = UUID.randomUUID();
                UUID correlationId = UUID.randomUUID();

                UUID sourceAccountId = UUID.randomUUID();
                UUID destinationAccountId = UUID.randomUUID();

                Instant startedAt =
                                Instant.parse("2026-10-20T10:00:00Z");
                Instant debitRequestedAt = startedAt.plusMillis(20);
                Instant debitCompletedAt = startedAt.plusMillis(100);
                Instant creditRequestedAt = startedAt.plusMillis(110);
                Instant creditCompletedAt = startedAt.plusMillis(500);
                Instant completedAt = creditCompletedAt;

                AnomalyTransferDetails transferDetails =
                                new AnomalyTransferDetails(
                                                BankCode.BANK_B,
                                                BankCode.BANK_A,
                                                sourceAccountId,
                                                destinationAccountId,
                                                new BigDecimal("250.00"),
                                                "TRY",
                                                "COMPLETED",
                                                startedAt,
                                                debitRequestedAt,
                                                debitCompletedAt,
                                                creditRequestedAt,
                                                creditCompletedAt,
                                                completedAt);

                AnomalyFeatures features = new AnomalyFeatures(
                                new BigDecimal("250.00"),
                                500,
                                80,
                                390,
                                2,
                                3);

                AnomalyScoreRecord score = new AnomalyScoreRecord(
                                transferId,
                                correlationId,
                                0.88,
                                "iforest-test-v1",
                                true,
                                completedAt,
                                transferDetails,
                                features,
                                0.70);

                when(analysisService.analyze(
                                any(Instant.class),
                                any(Instant.class)))
                                .thenReturn(new ReconciliationAnalysisResult(
                                                1,
                                                List.of(),
                                                List.of(score)));

                ResponseEntity<String> runResponse = postRun("2026-10-20");

                assertThat(runResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                ResponseEntity<String> historyResponse = getAnomalies(
                                "2026-10-20",
                                "2026-10-20",
                                0,
                                20,
                                true,
                                "operations-test-token");

                assertThat(historyResponse.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode history = objectMapper.readTree(historyResponse.getBody());

                assertThat(history.path("totalElements").asLong())
                                .isEqualTo(1);

                JsonNode record = history.path("content").get(0);

                assertThat(record.path("transferId").asText())
                                .isEqualTo(transferId.toString());

                assertThat(record.at("/transferDetails/sourceBank").asText())
                                .isEqualTo("BANK_B");

                assertThat(record.at("/transferDetails/destinationBank").asText())
                                .isEqualTo("BANK_A");

                assertThat(record.at("/transferDetails/fromAccountId").asText())
                                .isEqualTo(sourceAccountId.toString());

                assertThat(record.at("/transferDetails/toAccountId").asText())
                                .isEqualTo(destinationAccountId.toString());

                assertThat(record.at("/transferDetails/amount").decimalValue())
                                .isEqualByComparingTo("250.00");

                assertThat(record.at("/transferDetails/currency").asText())
                                .isEqualTo("TRY");

                assertThat(record.at("/features/transactionDurationMs").asLong())
                                .isEqualTo(500);

                assertThat(record.at("/features/debitProcessingTimeMs").asLong())
                                .isEqualTo(80);

                assertThat(record.at("/features/creditProcessingTimeMs").asLong())
                                .isEqualTo(390);

                assertThat(record.at("/features/transactionsLast10min").asInt())
                                .isEqualTo(2);

                assertThat(record.at("/features/transactionsLast1h").asInt())
                                .isEqualTo(3);

                assertThat(record.path("anomalyScoreThreshold").asDouble())
                                .isEqualTo(0.70);
        }
}
package com.fintech.payment.a.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fintech.payment.a.support.PaymentATestSecurityConfiguration;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.kafka.enabled=false",
                "app.outbox.relay.enabled=false"
        })
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PaymentATestSecurityConfiguration.class)
class AccountOpeningApiIntegrationTest {

    @SuppressWarnings("resource")
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("payment_a_account_opening_test_db")
                    .withUsername("payment_a_account_opening_user")
                    .withPassword("payment_a_account_opening_password");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final String CUSTOMER_A_TOKEN =
            "customer-a-test-token";

    private static final String CUSTOMER_NO_ROLE_TOKEN =
            "customer-no-role-test-token";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TestRestTemplate restTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM account_openings");
        jdbcTemplate.update("DELETE FROM internal_transfers");
        jdbcTemplate.update("DELETE FROM ledger_entries");
        jdbcTemplate.update("DELETE FROM outbox_events");
        jdbcTemplate.update("DELETE FROM inbox_messages");
        jdbcTemplate.update("DELETE FROM accounts");
    }

    @Test
    void shouldOpenAccountWithAuthenticatedCustomerOwnershipAndServerManagedDefaults() {

        ResponseEntity<JsonNode> response = openAccount(
                CUSTOMER_A_TOKEN,
                "TRY",
                "bank-a-open-try-001");

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        JsonNode body = response.getBody();

        assertThat(body).isNotNull();

        UUID accountId = UUID.fromString(
                body.path("accountId").asText());

        String accountNumber = body.path("accountNumber").asText();

        assertThat(accountNumber)
                .startsWith("BANKA-")
                .hasSize(38);

        assertThat(body.path("balance").decimalValue())
                .isEqualByComparingTo("0");

        assertThat(body.path("currency").asText())
                .isEqualTo("TRY");

        assertThat(body.path("status").asText())
                .isEqualTo("ACTIVE");

        assertThat(body.has("ownerSubject"))
                .isFalse();

        String ownerSubject = jdbcTemplate.queryForObject(
                "SELECT owner_subject FROM accounts WHERE id = ?",
                String.class,
                accountId);

        assertThat(ownerSubject)
                .isEqualTo("customer-a-subject");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT balance FROM accounts WHERE id = ?",
                BigDecimal.class,
                accountId))
                .isEqualByComparingTo("0");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM account_openings WHERE account_id = ?",
                Long.class,
                accountId))
                .isEqualTo(1L);
    }

    @Test
    void shouldAllowCustomerToOpenMultipleAccountsWithDifferentCurrencies() {

        ResponseEntity<JsonNode> tryResponse = openAccount(
                CUSTOMER_A_TOKEN,
                "TRY",
                "bank-a-multiple-try-001");

        ResponseEntity<JsonNode> usdResponse = openAccount(
                CUSTOMER_A_TOKEN,
                "USD",
                "bank-a-multiple-usd-001");

        assertThat(tryResponse.getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(usdResponse.getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(tryResponse.getBody()).isNotNull();
        assertThat(usdResponse.getBody()).isNotNull();

        assertThat(tryResponse.getBody().path("accountId").asText())
                .isNotEqualTo(usdResponse.getBody().path("accountId").asText());

        assertThat(tryResponse.getBody().path("accountNumber").asText())
                .isNotEqualTo(usdResponse.getBody().path("accountNumber").asText());

        assertThat(tryResponse.getBody().path("currency").asText())
                .isEqualTo("TRY");

        assertThat(usdResponse.getBody().path("currency").asText())
                .isEqualTo("USD");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accounts WHERE owner_subject = ?",
                Long.class,
                "customer-a-subject"))
                .isEqualTo(2L);
    }

    @Test
    void shouldReturnExistingAccountWhenIdempotencyKeyIsReplayed() {

        String idempotencyKey = "bank-a-idempotent-opening-001";

        ResponseEntity<JsonNode> first = openAccount(
                CUSTOMER_A_TOKEN,
                "TRY",
                idempotencyKey);

        ResponseEntity<JsonNode> replay = openAccount(
                CUSTOMER_A_TOKEN,
                "TRY",
                idempotencyKey);

        assertThat(first.getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(replay.getStatusCode())
                .isEqualTo(HttpStatus.OK);

        assertThat(first.getBody()).isNotNull();
        assertThat(replay.getBody()).isNotNull();

        assertThat(replay.getBody().path("accountId").asText())
                .isEqualTo(first.getBody().path("accountId").asText());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accounts WHERE owner_subject = ?",
                Long.class,
                "customer-a-subject"))
                .isEqualTo(1L);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM account_openings",
                Long.class))
                .isEqualTo(1L);
    }

    @Test
    void shouldRejectIdempotencyKeyReuseWithDifferentCurrency() {

        String idempotencyKey = "bank-a-conflicting-opening-001";

        ResponseEntity<JsonNode> first = openAccount(
                CUSTOMER_A_TOKEN,
                "TRY",
                idempotencyKey);

        ResponseEntity<JsonNode> conflicting = openAccount(
                CUSTOMER_A_TOKEN,
                "USD",
                idempotencyKey);

        assertThat(first.getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(conflicting.getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accounts WHERE owner_subject = ?",
                Long.class,
                "customer-a-subject"))
                .isEqualTo(1L);
    }

    @Test
    void shouldNotAllowClientToChooseAccountOwnerNumberBalanceOrStatus() {

        Map<String, Object> request = Map.of(
                "currency", "TRY",
                "idempotencyKey", "bank-a-server-managed-values-001",
                "ownerSubject", "attacker-subject",
                "accountNumber", "BANKA-ATTACKER",
                "balance", 999999.00,
                "status", "CLOSED");

        ResponseEntity<JsonNode> response = exchange(
                CUSTOMER_A_TOKEN,
                request);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(response.getBody()).isNotNull();

        UUID accountId = UUID.fromString(
                response.getBody().path("accountId").asText());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT owner_subject FROM accounts WHERE id = ?",
                String.class,
                accountId))
                .isEqualTo("customer-a-subject");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT account_number FROM accounts WHERE id = ?",
                String.class,
                accountId))
                .startsWith("BANKA-")
                .isNotEqualTo("BANKA-ATTACKER");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT balance FROM accounts WHERE id = ?",
                BigDecimal.class,
                accountId))
                .isEqualByComparingTo("0");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM accounts WHERE id = ?",
                String.class,
                accountId))
                .isEqualTo("ACTIVE");
    }

    @Test
    void shouldRejectAccountOpeningWithoutBearerToken() {

        ResponseEntity<JsonNode> response = openAccount(
                null,
                "TRY",
                "bank-a-no-token-001");

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shouldRejectAccountOpeningWithoutCustomerRole() {

        ResponseEntity<JsonNode> response = openAccount(
                CUSTOMER_NO_ROLE_TOKEN,
                "TRY",
                "bank-a-no-role-001");

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void shouldRejectInvalidCurrency() {

        ResponseEntity<JsonNode> response = openAccount(
                CUSTOMER_A_TOKEN,
                "INVALID",
                "bank-a-invalid-currency-001");

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accounts",
                Long.class))
                .isZero();
    }

    @Test
    void shouldExposeAccountOpeningEndpointInOpenApiDocument() {

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(CUSTOMER_A_TOKEN);

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                url("/v3/api-docs"),
                HttpMethod.GET,
                new HttpEntity<>(headers),
                JsonNode.class);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.OK);

        assertThat(response.getBody()).isNotNull();

        JsonNode accountPath = response.getBody()
                .path("paths")
                .path("/api/v1/accounts");

        assertThat(accountPath.has("get")).isTrue();
        assertThat(accountPath.has("post")).isTrue();
    }

    private ResponseEntity<JsonNode> openAccount(
            String token,
            String currency,
            String idempotencyKey) {

        return exchange(
                token,
                Map.of(
                        "currency", currency,
                        "idempotencyKey", idempotencyKey));
    }

    private ResponseEntity<JsonNode> exchange(
            String token,
            Map<String, Object> request) {

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        if (token != null) {
            headers.setBearerAuth(token);
        }

        return restTemplate.exchange(
                url("/api/v1/accounts"),
                HttpMethod.POST,
                new HttpEntity<>(request, headers),
                JsonNode.class);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}

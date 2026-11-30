package com.fintech.payment.b.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.payment.b.support.PaymentBPostgresTestResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;

@QuarkusTest
@QuarkusTestResource(PaymentBPostgresTestResource.class)
class AccountOpeningApiIntegrationTest {

        private static final String OWNER = "customer-subject";

        private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

        @TestHTTPResource("/api/v1/bank-b/accounts")
        URL accountsEndpoint;

        @Inject
        DataSource dataSource;

        @Inject
        ObjectMapper objectMapper;

        @BeforeEach
        void cleanDatabase() throws Exception {
                try (Connection connection = dataSource.getConnection();
                                Statement statement = connection.createStatement()) {

                        statement.executeUpdate("DELETE FROM account_openings");
                        statement.executeUpdate("DELETE FROM internal_transfers");
                        statement.executeUpdate("DELETE FROM outbox_events");
                        statement.executeUpdate("DELETE FROM inbox_messages");
                        statement.executeUpdate("DELETE FROM ledger_entries");
                        statement.executeUpdate("DELETE FROM accounts");
                }
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldOpenAccountWithAuthenticatedOwnerAndServerManagedDefaults()
                        throws Exception {

                HttpResponse<String> response = openAccount(
                                "TRY",
                                "bank-b-open-try-001");

                assertEquals(201, response.statusCode(), response.body());

                JsonNode body = objectMapper.readTree(response.body());

                UUID accountId = UUID.fromString(
                                body.path("accountId").asText());

                String accountNumber = body.path("accountNumber").asText();

                assertTrue(accountNumber.startsWith("BANKB-"));
                assertEquals(38, accountNumber.length());

                assertEquals(0, body.path("balance").decimalValue()
                                .compareTo(java.math.BigDecimal.ZERO));

                assertEquals("TRY", body.path("currency").asText());
                assertEquals("ACTIVE", body.path("status").asText());

                assertFalse(body.has("ownerSubject"));

                assertEquals(
                                OWNER,
                                queryString(
                                                "SELECT owner_subject FROM accounts WHERE id = ?",
                                                accountId));

                assertEquals(
                                1L,
                                queryLong(
                                                "SELECT COUNT(*) FROM account_openings WHERE account_id = ?",
                                                accountId));
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldAllowCustomerToOpenMultipleAccountsWithDifferentCurrencies()
                        throws Exception {

                HttpResponse<String> tryResponse = openAccount(
                                "TRY",
                                "bank-b-multiple-try-001");

                HttpResponse<String> usdResponse = openAccount(
                                "USD",
                                "bank-b-multiple-usd-001");

                assertEquals(201, tryResponse.statusCode(), tryResponse.body());
                assertEquals(201, usdResponse.statusCode(), usdResponse.body());

                JsonNode tryBody = objectMapper.readTree(tryResponse.body());
                JsonNode usdBody = objectMapper.readTree(usdResponse.body());

                assertNotEquals(
                                tryBody.path("accountId").asText(),
                                usdBody.path("accountId").asText());

                assertNotEquals(
                                tryBody.path("accountNumber").asText(),
                                usdBody.path("accountNumber").asText());

                assertEquals("TRY", tryBody.path("currency").asText());
                assertEquals("USD", usdBody.path("currency").asText());

                assertEquals(
                                2L,
                                queryLong(
                                                "SELECT COUNT(*) FROM accounts WHERE owner_subject = ?",
                                                OWNER));
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldReturnExistingAccountWhenIdempotencyKeyIsReplayed()
                        throws Exception {

                String idempotencyKey = "bank-b-replay-opening-001";

                HttpResponse<String> first = openAccount(
                                "TRY",
                                idempotencyKey);

                HttpResponse<String> replay = openAccount(
                                "TRY",
                                idempotencyKey);

                assertEquals(201, first.statusCode(), first.body());
                assertEquals(200, replay.statusCode(), replay.body());

                JsonNode firstBody = objectMapper.readTree(first.body());
                JsonNode replayBody = objectMapper.readTree(replay.body());

                assertEquals(
                                firstBody.path("accountId").asText(),
                                replayBody.path("accountId").asText());

                assertEquals(
                                1L,
                                queryLong(
                                                "SELECT COUNT(*) FROM accounts WHERE owner_subject = ?",
                                                OWNER));

                assertEquals(
                                1L,
                                queryLong("SELECT COUNT(*) FROM account_openings"));
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldRejectIdempotencyKeyReuseWithDifferentCurrency()
                        throws Exception {

                String idempotencyKey = "bank-b-conflict-opening-001";

                HttpResponse<String> first = openAccount(
                                "TRY",
                                idempotencyKey);

                HttpResponse<String> conflicting = openAccount(
                                "USD",
                                idempotencyKey);

                assertEquals(201, first.statusCode(), first.body());
                assertEquals(409, conflicting.statusCode(), conflicting.body());

                assertEquals(
                                1L,
                                queryLong(
                                                "SELECT COUNT(*) FROM accounts WHERE owner_subject = ?",
                                                OWNER));
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldRejectInvalidCurrencyWithoutCreatingAccount()
                        throws Exception {

                HttpResponse<String> response = openAccount(
                                "INVALID",
                                "bank-b-invalid-currency-001");

                assertEquals(400, response.statusCode(), response.body());

                assertEquals(
                                0L,
                                queryLong("SELECT COUNT(*) FROM accounts"));

                assertEquals(
                                0L,
                                queryLong("SELECT COUNT(*) FROM account_openings"));
        }

        @Test
        void shouldRejectAccountOpeningWithoutAuthentication()
                        throws Exception {

                HttpResponse<String> response = openAccount(
                                "TRY",
                                "bank-b-unauthenticated-001");

                assertEquals(401, response.statusCode());
        }

        @Test
        @TestSecurity(user = "operations-user", roles = { "OPERATIONS" })
        void shouldRejectUserWithoutCustomerRole()
                        throws Exception {

                HttpResponse<String> response = openAccount(
                                "TRY",
                                "bank-b-no-customer-role-001");

                assertEquals(403, response.statusCode());
        }

        private HttpResponse<String> openAccount(
                        String currency,
                        String idempotencyKey) throws Exception {

                String requestBody = objectMapper.writeValueAsString(
                                Map.of(
                                                "currency", currency,
                                                "idempotencyKey", idempotencyKey));

                HttpRequest request = HttpRequest.newBuilder()
                                .uri(URI.create(accountsEndpoint.toString()))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                                .build();

                return HTTP_CLIENT.send(
                                request,
                                HttpResponse.BodyHandlers.ofString());
        }

        private long queryLong(String sql, Object... parameters)
                        throws Exception {

                try (Connection connection = dataSource.getConnection();
                                PreparedStatement statement = connection.prepareStatement(sql)) {

                        for (int index = 0; index < parameters.length; index++) {
                                statement.setObject(index + 1, parameters[index]);
                        }

                        try (ResultSet resultSet = statement.executeQuery()) {
                                assertTrue(resultSet.next());
                                return resultSet.getLong(1);
                        }
                }
        }

        private String queryString(String sql, Object... parameters)
                        throws Exception {

                try (Connection connection = dataSource.getConnection();
                                PreparedStatement statement = connection.prepareStatement(sql)) {

                        for (int index = 0; index < parameters.length; index++) {
                                statement.setObject(index + 1, parameters[index]);
                        }

                        try (ResultSet resultSet = statement.executeQuery()) {
                                assertTrue(resultSet.next());
                                return resultSet.getString(1);
                        }
                }
        }
}

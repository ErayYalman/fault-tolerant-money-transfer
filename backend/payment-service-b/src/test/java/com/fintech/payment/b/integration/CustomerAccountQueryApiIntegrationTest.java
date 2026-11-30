package com.fintech.payment.b.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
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
class CustomerAccountQueryApiIntegrationTest {

        private static final String OWNER = "customer-subject";
        private static final String OTHER_OWNER = "another-customer-subject";

        private static final Instant INITIAL_AT = Instant.parse("2026-11-28T10:00:00Z");

        private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

        @TestHTTPResource("/api/v1/bank-b/accounts")
        URL accountsEndpoint;

        @Inject
        DataSource dataSource;

        @Inject
        ObjectMapper objectMapper;

        @BeforeEach
        void cleanDatabase() throws SQLException {
                try (Connection connection = dataSource.getConnection();
                                Statement statement = connection.createStatement()) {

                        statement.executeUpdate("DELETE FROM internal_transfers");
                        statement.executeUpdate("DELETE FROM outbox_events");
                        statement.executeUpdate("DELETE FROM inbox_messages");
                        statement.executeUpdate("DELETE FROM ledger_entries");
                        statement.executeUpdate("DELETE FROM account_openings");
                        statement.executeUpdate("DELETE FROM accounts");
                }
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldReturnOnlyAuthenticatedCustomersAccountsWithPagination()
                        throws Exception {

                UUID firstAccount = createAccount(
                                OWNER, "BANK-B-OWN-001",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID secondAccount = createAccount(
                                OWNER, "BANK-B-OWN-002",
                                new BigDecimal("2000.00"), "ACTIVE");

                createAccount(
                                OTHER_OWNER, "BANK-B-FOREIGN-001",
                                new BigDecimal("5000.00"), "ACTIVE");

                HttpResponse<String> firstResponse = getAccounts(0, 1);

                HttpResponse<String> secondResponse = getAccounts(1, 1);

                assertEquals(
                                200,
                                firstResponse.statusCode(),
                                firstResponse.body());

                assertEquals(
                                200,
                                secondResponse.statusCode(),
                                secondResponse.body());

                JsonNode firstPage = objectMapper.readTree(firstResponse.body());
                JsonNode secondPage = objectMapper.readTree(secondResponse.body());

                assertEquals(1, firstPage.path("content").size());
                assertEquals(1, secondPage.path("content").size());

                assertEquals(2, firstPage.path("totalElements").asInt());
                assertEquals(2, firstPage.path("totalPages").asInt());

                assertEquals(
                                firstAccount.toString(),
                                firstPage.path("content").get(0)
                                                .path("accountId").asText());

                assertEquals(
                                secondAccount.toString(),
                                secondPage.path("content").get(0)
                                                .path("accountId").asText());

                assertFalse(firstResponse.body().contains(OTHER_OWNER));
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldReturnOwnAccountLedgerNewestFirstWithPagination()
                        throws Exception {

                UUID accountId = createAccount(
                                OWNER,
                                "BANK-B-LEDGER-OWN-001",
                                new BigDecimal("1000.00"),
                                "ACTIVE");

                UUID firstCorrelationId = UUID.randomUUID();
                UUID secondCorrelationId = UUID.randomUUID();

                insertLedger(
                                accountId,
                                firstCorrelationId,
                                "CREDIT",
                                new BigDecimal("10.00"),
                                new BigDecimal("100.00"),
                                new BigDecimal("110.00"),
                                INITIAL_AT);

                insertLedger(
                                accountId,
                                secondCorrelationId,
                                "DEBIT",
                                new BigDecimal("20.00"),
                                new BigDecimal("110.00"),
                                new BigDecimal("90.00"),
                                INITIAL_AT.plusSeconds(60));

                HttpResponse<String> firstResponse = getLedger(accountId, 0, 1);

                HttpResponse<String> secondResponse = getLedger(accountId, 1, 1);

                assertEquals(
                                200,
                                firstResponse.statusCode(),
                                firstResponse.body());

                assertEquals(
                                200,
                                secondResponse.statusCode(),
                                secondResponse.body());

                JsonNode firstPage = objectMapper.readTree(firstResponse.body());
                JsonNode secondPage = objectMapper.readTree(secondResponse.body());

                assertEquals(1, firstPage.path("content").size());
                assertEquals(2, firstPage.path("totalElements").asInt());
                assertEquals(2, firstPage.path("totalPages").asInt());

                assertEquals(
                                secondCorrelationId.toString(),
                                firstPage.path("content").get(0)
                                                .path("correlationId").asText());

                assertEquals(
                                "DEBIT",
                                firstPage.path("content").get(0)
                                                .path("entryType").asText());

                assertEquals(
                                firstCorrelationId.toString(),
                                secondPage.path("content").get(0)
                                                .path("correlationId").asText());

                assertEquals(
                                "CREDIT",
                                secondPage.path("content").get(0)
                                                .path("entryType").asText());
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldReturn404ForAnotherCustomersAccountLedger()
                        throws Exception {

                UUID foreignAccountId = createAccount(
                                OTHER_OWNER,
                                "BANK-B-LEDGER-FOREIGN-001",
                                new BigDecimal("500.00"),
                                "ACTIVE");

                insertLedger(
                                foreignAccountId,
                                UUID.randomUUID(),
                                "CREDIT",
                                new BigDecimal("10.00"),
                                new BigDecimal("100.00"),
                                new BigDecimal("110.00"),
                                INITIAL_AT);

                HttpResponse<String> response = getLedger(foreignAccountId, 0, 20);

                assertEquals(404, response.statusCode());

                assertEquals(1L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        @TestSecurity(user = OWNER, roles = { "CUSTOMER" })
        void shouldRejectInvalidPaginationParameters()
                        throws Exception {

                HttpResponse<String> response = getAccounts(0, 101);

                assertEquals(400, response.statusCode());
        }

        @Test
        void shouldRejectRequestWithoutAuthentication()
                        throws Exception {

                HttpResponse<String> response = getAccounts(0, 20);

                assertEquals(401, response.statusCode());
        }

        @Test
        @TestSecurity(user = "operations-user", roles = { "OPERATIONS" })
        void shouldRejectUserWithoutCustomerRole()
                        throws Exception {

                HttpResponse<String> response = getAccounts(0, 20);

                assertEquals(403, response.statusCode());
        }

        private HttpResponse<String> getAccounts(
                        int page,
                        int size) throws Exception {

                URI uri = URI.create(
                                accountsEndpoint
                                                + "?page=" + page
                                                + "&size=" + size);

                return HTTP_CLIENT.send(
                                HttpRequest.newBuilder(uri)
                                                .GET()
                                                .build(),
                                HttpResponse.BodyHandlers.ofString());
        }

        private HttpResponse<String> getLedger(
                        UUID accountId,
                        int page,
                        int size) throws Exception {

                URI uri = URI.create(
                                accountsEndpoint
                                                + "/" + accountId
                                                + "/ledger?page=" + page
                                                + "&size=" + size);

                return HTTP_CLIENT.send(
                                HttpRequest.newBuilder(uri)
                                                .GET()
                                                .build(),
                                HttpResponse.BodyHandlers.ofString());
        }

        private UUID createAccount(
                        String owner,
                        String accountNumber,
                        BigDecimal balance,
                        String status) throws SQLException {

                UUID accountId = UUID.randomUUID();

                try (Connection connection = dataSource.getConnection();
                                PreparedStatement statement = connection.prepareStatement(
                                                """
                                                                INSERT INTO accounts (
                                                                    id,
                                                                    account_number,
                                                                    owner_subject,
                                                                    balance,
                                                                    currency,
                                                                    status,
                                                                    version,
                                                                    updated_at
                                                                )
                                                                VALUES (?, ?, ?, ?, 'TRY', ?, 0, ?)
                                                                """)) {

                        statement.setObject(1, accountId);
                        statement.setString(2, accountNumber);
                        statement.setString(3, owner);
                        statement.setBigDecimal(4, balance);
                        statement.setString(5, status);
                        statement.setTimestamp(6, Timestamp.from(INITIAL_AT));

                        statement.executeUpdate();
                }

                return accountId;
        }

        private void insertLedger(
                        UUID accountId,
                        UUID correlationId,
                        String entryType,
                        BigDecimal amount,
                        BigDecimal balanceBefore,
                        BigDecimal balanceAfter,
                        Instant createdAt) throws SQLException {

                try (Connection connection = dataSource.getConnection();
                                PreparedStatement statement = connection.prepareStatement(
                                                """
                                                                INSERT INTO ledger_entries (
                                                                    id,
                                                                    transfer_id,
                                                                    correlation_id,
                                                                    account_id,
                                                                    amount,
                                                                    balance_before,
                                                                    balance_after,
                                                                    entry_type,
                                                                    status,
                                                                    created_at
                                                                )
                                                                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?)
                                                                """)) {

                        statement.setObject(1, UUID.randomUUID());
                        statement.setObject(2, UUID.randomUUID());
                        statement.setObject(3, correlationId);
                        statement.setObject(4, accountId);
                        statement.setBigDecimal(5, amount);
                        statement.setBigDecimal(6, balanceBefore);
                        statement.setBigDecimal(7, balanceAfter);
                        statement.setString(8, entryType);
                        statement.setTimestamp(9, Timestamp.from(createdAt));

                        statement.executeUpdate();
                }
        }

        private long count(String sql) throws SQLException {
                try (Connection connection = dataSource.getConnection();
                                Statement statement = connection.createStatement();
                                ResultSet rs = statement.executeQuery(sql)) {

                        rs.next();
                        return rs.getLong(1);
                }
        }
}

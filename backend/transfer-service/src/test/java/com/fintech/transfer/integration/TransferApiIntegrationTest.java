package com.fintech.transfer.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
import com.fintech.transfer.application.exception.RecipientLookupUnavailableException;
import com.fintech.transfer.application.messaging.TransferCommandEventTypes;
import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.model.RecipientAccount;
import com.fintech.transfer.domain.port.out.BankARecipientAccountLookupPort;
import com.fintech.transfer.domain.port.out.RecipientAccountLookupPort;
import com.fintech.transfer.support.TransferTestSecurityConfiguration;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TransferTestSecurityConfiguration.class)
class TransferApiIntegrationTest {

        @SuppressWarnings("resource")
        @Container
        static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                        .withDatabaseName("transfer_api_test_db")
                        .withUsername("transfer_api_test_user")
                        .withPassword("transfer_api_test_password");

        @DynamicPropertySource
        static void registerDataSourceProperties(
                        DynamicPropertyRegistry registry) {
                registry.add(
                                "spring.datasource.url",
                                POSTGRES::getJdbcUrl);

                registry.add(
                                "spring.datasource.username",
                                POSTGRES::getUsername);

                registry.add(
                                "spring.datasource.password",
                                POSTGRES::getPassword);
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
        private RecipientAccountLookupPort recipientAccountLookupPort;

        @MockitoBean
        private BankARecipientAccountLookupPort bankARecipientAccountLookupPort;

        @BeforeEach
        void cleanDatabase() {
                jdbcTemplate.update("DELETE FROM inbox_messages");
                jdbcTemplate.update("DELETE FROM outbox_events");
                jdbcTemplate.update("DELETE FROM saga_state");
                jdbcTemplate.update("DELETE FROM transfers");

                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-RECIPIENT-001"))
                                .thenReturn(Optional.of(
                                                new RecipientAccount(
                                                                UUID.fromString(
                                                                                "22222222-2222-2222-2222-222222222222"),
                                                                "BANK-B-RECIPIENT-001",
                                                                "TRY",
                                                                "ACTIVE")));

                when(bankARecipientAccountLookupPort.findByAccountNumber(
                                "BANKA-RECIPIENT-001"))
                                .thenReturn(Optional.of(
                                                new RecipientAccount(
                                                                UUID.fromString(
                                                                                "33333333-3333-3333-3333-333333333333"),
                                                                "BANKA-RECIPIENT-001",
                                                                "TRY",
                                                                "ACTIVE")));
        }

        @Test
        void shouldCreateTransfer() {
                String idempotencyKey = "integration-" + UUID.randomUUID();

                String request = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyKey);

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.CREATED);

                assertThat(response.getBody())
                                .contains("\"status\":\"DEBIT_REQUESTED\"")
                                .contains("\"idempotencyKey\":\""
                                                + idempotencyKey + "\"")
                                .contains("\"sourceBank\":\"BANK_A\"")
                                .contains("\"destinationBank\":\"BANK_B\"");
        }

        @Test
        void shouldReturnExistingTransferForDuplicateIdempotencyKey() {
                String idempotencyKey = "duplicate-" + UUID.randomUUID();

                String request = """
                                {
                                  "amount": 1000.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyKey);

                ResponseEntity<String> first = postTransfer(request);

                ResponseEntity<String> second = postTransfer(request);

                assertThat(first.getStatusCode())
                                .isEqualTo(HttpStatus.CREATED);

                assertThat(second.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                DocumentContext firstContext = JsonPath.parse(first.getBody());
                DocumentContext secondContext = JsonPath.parse(second.getBody());

                assertThat(secondContext.read("$.transferId", String.class))
                                .isEqualTo(firstContext.read("$.transferId", String.class));

                assertThat(secondContext.read("$.status", String.class))
                                .isEqualTo("DEBIT_REQUESTED");

                verify(recipientAccountLookupPort, times(1))
                                .findByAccountNumber("BANK-B-RECIPIENT-001");
        }

        @Test
        void shouldRejectDifferentContentForReusedIdempotencyKey() {
                String idempotencyKey = "fingerprint-conflict-" + UUID.randomUUID();

                String firstRequest = """
                                {
                                  "amount": 1000.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyKey);

                String conflictingRequest = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyKey);

                ResponseEntity<String> first = postTransfer(firstRequest);

                assertThat(first.getStatusCode())
                                .isEqualTo(HttpStatus.CREATED);

                ResponseEntity<String> conflicting = postTransfer(conflictingRequest);

                assertThat(conflicting.getStatusCode())
                                .isEqualTo(HttpStatus.CONFLICT);

                Long transferCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM transfers",
                                Long.class);

                Long sagaCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM saga_state",
                                Long.class);

                Long outboxCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM outbox_events",
                                Long.class);

                assertThat(transferCount).isEqualTo(1L);
                assertThat(sagaCount).isEqualTo(1L);
                assertThat(outboxCount).isEqualTo(1L);
        }

        @Test
        void shouldRejectSameSourceAndTargetAccount() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-RECIPIENT-001"))
                                .thenReturn(Optional.of(
                                                new RecipientAccount(
                                                                UUID.fromString(
                                                                                "11111111-1111-1111-1111-111111111111"),
                                                                "BANK-B-RECIPIENT-001",
                                                                "TRY",
                                                                "ACTIVE")));

                String request = """
                                {
                                  "amount": 1000.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "same-account-%s"
                                }
                                """.formatted(UUID.randomUUID());

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldPersistTransferSagaStateAndInitialCommand() throws Exception {
                String idempotencyKey = "outbox-integration-" + UUID.randomUUID();
                String expectedDebitEventType = TransferCommandEventTypes.debitRequested(BankCode.BANK_A);

                String request = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyKey);

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.CREATED);

                UUID transferId = UUID.fromString(
                                objectMapper.readTree(response.getBody())
                                                .get("transferId")
                                                .asText());

                String status = jdbcTemplate.queryForObject(
                                "SELECT status FROM transfers WHERE id = ?",
                                String.class,
                                transferId);

                Long sagaCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM saga_state WHERE transfer_id = ?",
                                Long.class,
                                transferId);

                Long outboxCount = jdbcTemplate.queryForObject(
                                """
                                                SELECT COUNT(*)
                                                FROM outbox_events
                                                WHERE aggregate_id = ?
                                                  AND event_type = ?
                                                  AND status = 'PENDING'
                                                """,
                                Long.class,
                                transferId,
                                expectedDebitEventType);

                assertThat(outboxCount).isEqualTo(1L);

                String outboxOwnerSubject = jdbcTemplate.queryForObject(
                                """
                                                SELECT payload ->> 'ownerSubject'
                                                FROM outbox_events
                                                WHERE aggregate_id = ?
                                                  AND event_type = ?
                                                """,
                                String.class,
                                transferId,
                                expectedDebitEventType);

                UUID persistedRecipientId = jdbcTemplate.queryForObject(
                                "SELECT to_account_id FROM transfers WHERE id = ?",
                                UUID.class,
                                transferId);

                assertThat(persistedRecipientId).isEqualTo(
                                UUID.fromString("22222222-2222-2222-2222-222222222222"));

                String persistedSourceBank = jdbcTemplate.queryForObject(
                                "SELECT source_bank FROM transfers WHERE id = ?",
                                String.class,
                                transferId);

                String persistedDestinationBank = jdbcTemplate.queryForObject(
                                "SELECT destination_bank FROM transfers WHERE id = ?",
                                String.class,
                                transferId);

                assertThat(persistedSourceBank).isEqualTo("BANK_A");
                assertThat(persistedDestinationBank).isEqualTo("BANK_B");

                assertThat(status).isEqualTo("DEBIT_REQUESTED");
                assertThat(sagaCount).isEqualTo(1L);
                assertThat(outboxOwnerSubject).isEqualTo("customer-user-1");
        }

        @Test
        void shouldCreateTransferFromBankBToBankA() throws Exception {
                String idempotencyKey = "bank-b-to-a-" + UUID.randomUUID();
                String expectedDebitEventType = TransferCommandEventTypes.debitRequested(BankCode.BANK_B);

                String request = """
                                {
                                  "amount": 2000.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_B",
                                  "destinationBank": "BANK_A",
                                  "fromAccountId": "44444444-4444-4444-4444-444444444444",
                                  "toAccountNumber": "BANKA-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyKey);

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.CREATED);

                assertThat(response.getBody())
                                .contains("\"status\":\"DEBIT_REQUESTED\"")
                                .contains("\"sourceBank\":\"BANK_B\"")
                                .contains("\"destinationBank\":\"BANK_A\"");

                UUID transferId = UUID.fromString(
                                objectMapper.readTree(response.getBody())
                                                .get("transferId")
                                                .asText());

                String persistedSourceBank = jdbcTemplate.queryForObject(
                                "SELECT source_bank FROM transfers WHERE id = ?",
                                String.class,
                                transferId);

                String persistedDestinationBank = jdbcTemplate.queryForObject(
                                "SELECT destination_bank FROM transfers WHERE id = ?",
                                String.class,
                                transferId);

                assertThat(persistedSourceBank).isEqualTo("BANK_B");
                assertThat(persistedDestinationBank).isEqualTo("BANK_A");

                Long outboxCount = jdbcTemplate.queryForObject(
                                """
                                                SELECT COUNT(*)
                                                FROM outbox_events
                                                WHERE aggregate_id = ?
                                                  AND event_type = ?
                                                  AND status = 'PENDING'
                                                """,
                                Long.class,
                                transferId,
                                expectedDebitEventType);

                assertThat(outboxCount).isEqualTo(1L);
        }

        @Test
        void shouldScopeIdempotencyKeyPerCustomerOwner() {
                String sharedIdempotencyKey = "scoped-idempotency-" + UUID.randomUUID();

                String request = """
                                {
                                  "amount": 2500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(sharedIdempotencyKey);

                ResponseEntity<String> customer1Create = postTransfer(request, "customer-test-token");
                assertThat(customer1Create.getStatusCode()).isEqualTo(HttpStatus.CREATED);

                String customer1TransferId = JsonPath.parse(customer1Create.getBody())
                                .read("$.transferId", String.class);

                String persistedOwner1 = jdbcTemplate.queryForObject(
                                "SELECT owner_subject FROM transfers WHERE id = ?",
                                String.class,
                                UUID.fromString(customer1TransferId));
                assertThat(persistedOwner1).isEqualTo("customer-user-1");

                ResponseEntity<String> customer1Retry = postTransfer(request, "customer-test-token");
                assertThat(customer1Retry.getStatusCode()).isEqualTo(HttpStatus.OK);
                assertThat(JsonPath.parse(customer1Retry.getBody()).read("$.transferId", String.class))
                                .isEqualTo(customer1TransferId);

                ResponseEntity<String> customer2Create = postTransfer(request, "another-customer-test-token");
                assertThat(customer2Create.getStatusCode()).isEqualTo(HttpStatus.CREATED);

                String customer2TransferId = JsonPath.parse(customer2Create.getBody())
                                .read("$.transferId", String.class);
                assertThat(customer2TransferId).isNotEqualTo(customer1TransferId);

                String persistedOwner2 = jdbcTemplate.queryForObject(
                                "SELECT owner_subject FROM transfers WHERE id = ?",
                                String.class,
                                UUID.fromString(customer2TransferId));
                assertThat(persistedOwner2).isEqualTo("customer-user-2");
        }

        @Test
        void shouldEnforceOwnerAccessWhenReadingTransfers() {
                String idempotencyKey = "owner-read-" + UUID.randomUUID();

                String request = """
                                {
                                  "amount": 1750.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyKey);

                ResponseEntity<String> createResponse = postTransfer(request, "customer-test-token");
                assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);

                UUID transferId = UUID.fromString(
                                JsonPath.parse(createResponse.getBody()).read("$.transferId", String.class));

                String persistedOwner = jdbcTemplate.queryForObject(
                                "SELECT owner_subject FROM transfers WHERE id = ?",
                                String.class,
                                transferId);
                assertThat(persistedOwner).isEqualTo("customer-user-1");

                ResponseEntity<String> ownReadResponse = getTransfer(transferId, "customer-test-token");
                assertThat(ownReadResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
                assertThat(JsonPath.parse(ownReadResponse.getBody()).read("$.transferId", String.class))
                                .isEqualTo(transferId.toString());

                ResponseEntity<String> otherCustomerReadResponse = getTransfer(
                                transferId,
                                "another-customer-test-token");
                assertThat(otherCustomerReadResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

                ResponseEntity<String> missingTransferReadResponse = getTransfer(
                                UUID.randomUUID(),
                                "another-customer-test-token");
                assertThat(missingTransferReadResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void shouldReturnOnlyTransfersOwnedByAuthenticatedCustomer() {
                UUID firstTransferId = createTransfer(
                                "customer-test-token",
                                "history-own-1-");
                UUID secondTransferId = createTransfer(
                                "customer-test-token",
                                "history-own-2-");
                UUID thirdTransferId = createTransfer(
                                "customer-test-token",
                                "history-own-3-");

                UUID otherCustomerTransferId = createTransfer(
                                "another-customer-test-token",
                                "history-other-1-");

                ResponseEntity<String> response = getTransfers(
                                "customer-test-token",
                                0,
                                20);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

                DocumentContext context = JsonPath.parse(response.getBody());

                List<String> transferIds = context.read("$.content[*].transferId");

                assertThat(transferIds)
                                .hasSize(3)
                                .containsExactlyInAnyOrder(
                                                firstTransferId.toString(),
                                                secondTransferId.toString(),
                                                thirdTransferId.toString())
                                .doesNotContain(otherCustomerTransferId.toString());

                assertThat(response.getBody()).doesNotContain("ownerSubject");
        }

        @Test
        void shouldReturnTransferHistoryWithStablePagination() {
                UUID firstTransferId = createTransfer(
                                "customer-test-token",
                                "history-page-1-");
                UUID secondTransferId = createTransfer(
                                "customer-test-token",
                                "history-page-2-");
                UUID thirdTransferId = createTransfer(
                                "customer-test-token",
                                "history-page-3-");

                ResponseEntity<String> firstPageResponse = getTransfers(
                                "customer-test-token",
                                0,
                                2);

                assertThat(firstPageResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

                DocumentContext firstPage = JsonPath.parse(firstPageResponse.getBody());

                List<String> firstPageIds = firstPage.read("$.content[*].transferId");

                assertThat(firstPageIds).hasSize(2);
                assertThat(firstPage.read("$.page", Integer.class)).isZero();
                assertThat(firstPage.read("$.size", Integer.class)).isEqualTo(2);
                assertThat(firstPage.read("$.totalElements", Integer.class)).isEqualTo(3);
                assertThat(firstPage.read("$.totalPages", Integer.class)).isEqualTo(2);

                ResponseEntity<String> secondPageResponse = getTransfers(
                                "customer-test-token",
                                1,
                                2);

                assertThat(secondPageResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

                DocumentContext secondPage = JsonPath.parse(secondPageResponse.getBody());

                List<String> secondPageIds = secondPage.read("$.content[*].transferId");

                assertThat(secondPageIds).hasSize(1);
                assertThat(secondPage.read("$.page", Integer.class)).isEqualTo(1);
                assertThat(secondPage.read("$.size", Integer.class)).isEqualTo(2);
                assertThat(secondPage.read("$.totalElements", Integer.class)).isEqualTo(3);
                assertThat(secondPage.read("$.totalPages", Integer.class)).isEqualTo(2);

                List<String> allIds = new ArrayList<>();
                allIds.addAll(firstPageIds);
                allIds.addAll(secondPageIds);

                assertThat(allIds)
                                .hasSize(3)
                                .doesNotHaveDuplicates()
                                .containsExactlyInAnyOrder(
                                                firstTransferId.toString(),
                                                secondTransferId.toString(),
                                                thirdTransferId.toString());
        }

        @Test
        void shouldReturnEmptyHistoryWhenCustomerHasNoTransfers() {
                ResponseEntity<String> response = getTransfers(
                                "another-customer-test-token",
                                0,
                                20);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

                DocumentContext context = JsonPath.parse(response.getBody());

                assertThat(context.read("$.content[*].transferId", List.class)).isEmpty();
                assertThat(context.read("$.page", Integer.class)).isZero();
                assertThat(context.read("$.size", Integer.class)).isEqualTo(20);
                assertThat(context.read("$.totalElements", Integer.class)).isZero();
                assertThat(context.read("$.totalPages", Integer.class)).isZero();
        }

        @Test
        void shouldRejectNegativePageNumber() {
                ResponseEntity<String> response = getTransfers(
                                "customer-test-token",
                                -1,
                                20);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldRejectPageSizeGreaterThanMaximum() {
                ResponseEntity<String> response = getTransfers(
                                "customer-test-token",
                                0,
                                101);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldRejectRequestWithoutBearerToken() {
                ResponseEntity<String> response = restTemplate.exchange(
                                "http://localhost:" + port + "/api/v1/transfers?page=0&size=20",
                                HttpMethod.GET,
                                new HttpEntity<>(new HttpHeaders()),
                                String.class);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void shouldRejectOperationsUserFromTransferHistory() {
                ResponseEntity<String> response = getTransfers(
                                "operations-test-token",
                                0,
                                20);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void shouldReturnRecipientSummaryForAuthenticatedCustomer() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-RECIPIENT-001"))
                                .thenReturn(Optional.of(
                                                new RecipientAccount(
                                                                UUID.fromString(
                                                                                "11111111-1111-1111-1111-111111111111"),
                                                                "BANK-B-RECIPIENT-001",
                                                                "TRY",
                                                                "ACTIVE")));

                ResponseEntity<String> response = getRecipient(
                                "BANK-B-RECIPIENT-001",
                                "customer-test-token",
                                "BANK_B");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
                assertThat(response.getBody())
                                .contains("BANK-B-RECIPIENT-001")
                                .contains("\"currency\":\"TRY\"")
                                .contains("\"status\":\"ACTIVE\"")
                                .doesNotContain("accountId")
                                .doesNotContain("balance")
                                .doesNotContain("ownerSubject");

                verify(recipientAccountLookupPort, times(1))
                                .findByAccountNumber("BANK-B-RECIPIENT-001");
                verifyNoInteractions(bankARecipientAccountLookupPort);
        }

        @Test
        void shouldReturnRecipientSummaryForBankA() {
                when(bankARecipientAccountLookupPort.findByAccountNumber(
                                "BANKA-RECIPIENT-001"))
                                .thenReturn(Optional.of(
                                                new RecipientAccount(
                                                                UUID.fromString(
                                                                                "33333333-3333-3333-3333-333333333333"),
                                                                "BANKA-RECIPIENT-001",
                                                                "TRY",
                                                                "ACTIVE")));

                ResponseEntity<String> response = getRecipient(
                                "BANKA-RECIPIENT-001",
                                "customer-test-token",
                                "BANK_A");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
                assertThat(response.getBody())
                                .contains("BANKA-RECIPIENT-001")
                                .contains("\"currency\":\"TRY\"")
                                .contains("\"status\":\"ACTIVE\"")
                                .doesNotContain("accountId")
                                .doesNotContain("balance")
                                .doesNotContain("ownerSubject");

                verify(bankARecipientAccountLookupPort, times(1))
                                .findByAccountNumber("BANKA-RECIPIENT-001");
                verifyNoInteractions(recipientAccountLookupPort);
        }

        @Test
        void shouldReturnNotFoundWhenRecipientDoesNotExist() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-MISSING-001"))
                                .thenReturn(Optional.empty());

                ResponseEntity<String> response = getRecipient(
                                "BANK-B-MISSING-001",
                                "customer-test-token");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void shouldRejectRecipientLookupWithoutBearerToken() {
                ResponseEntity<String> response = restTemplate.exchange(
                                "http://localhost:" + port
                                                + "/api/v1/recipients/BANK-B-RECIPIENT-001",
                                HttpMethod.GET,
                                new HttpEntity<>(new HttpHeaders()),
                                String.class);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void shouldRejectOperationsFromRecipientLookup() {
                ResponseEntity<String> response = getRecipient(
                                "BANK-B-RECIPIENT-001",
                                "operations-test-token");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                verifyNoInteractions(recipientAccountLookupPort);
        }

        @Test
        void shouldRejectForeignClientEvenWhenItClaimsCustomerRole() {
                ResponseEntity<String> response = getRecipient(
                                "BANK-B-RECIPIENT-001",
                                "foreign-customer-test-token");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                verifyNoInteractions(recipientAccountLookupPort);
        }

        @Test
        void shouldRejectAccountNumberLongerThanMaximumLength() {
                ResponseEntity<String> response = getRecipient(
                                "A".repeat(51),
                                "customer-test-token");

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                verifyNoInteractions(recipientAccountLookupPort);
        }

        @Test
        void shouldReturnServiceUnavailableWhenRecipientLookupFails() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-RECIPIENT-001"))
                                .thenThrow(new RecipientLookupUnavailableException());

                ResponseEntity<String> response = getRecipient(
                                "BANK-B-RECIPIENT-001",
                                "customer-test-token");

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        @Test
        void shouldNotCreateTransferWhenRecipientDoesNotExist() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-MISSING-001"))
                                .thenReturn(Optional.empty());

                String request = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-MISSING-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted("missing-recipient-" + UUID.randomUUID());

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

                Long transferCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM transfers",
                                Long.class);

                Long sagaCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM saga_state",
                                Long.class);

                Long outboxCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM outbox_events",
                                Long.class);

                assertThat(transferCount).isZero();
                assertThat(sagaCount).isZero();
                assertThat(outboxCount).isZero();
        }

        @Test
        void shouldNotCreateTransferWhenRecipientIsInactive() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-RECIPIENT-001"))
                                .thenReturn(Optional.of(
                                                new RecipientAccount(
                                                                UUID.randomUUID(),
                                                                "BANK-B-RECIPIENT-001",
                                                                "TRY",
                                                                "FROZEN")));

                String request = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted("inactive-recipient-" + UUID.randomUUID());

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

                Long transferCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM transfers",
                                Long.class);

                Long sagaCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM saga_state",
                                Long.class);

                Long outboxCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM outbox_events",
                                Long.class);

                assertThat(transferCount).isZero();
                assertThat(sagaCount).isZero();
                assertThat(outboxCount).isZero();
        }

        @Test
        void shouldNotCreateTransferWhenRecipientCurrencyDoesNotMatch() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-RECIPIENT-001"))
                                .thenReturn(Optional.of(
                                                new RecipientAccount(
                                                                UUID.randomUUID(),
                                                                "BANK-B-RECIPIENT-001",
                                                                "USD",
                                                                "ACTIVE")));

                String request = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted("currency-mismatch-" + UUID.randomUUID());

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

                Long transferCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM transfers",
                                Long.class);

                Long sagaCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM saga_state",
                                Long.class);

                Long outboxCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM outbox_events",
                                Long.class);

                assertThat(transferCount).isZero();
                assertThat(sagaCount).isZero();
                assertThat(outboxCount).isZero();
        }

        @Test
        void shouldNotCreateTransferWhenRecipientLookupIsUnavailable() {
                when(recipientAccountLookupPort.findByAccountNumber(
                                "BANK-B-RECIPIENT-001"))
                                .thenThrow(new RecipientLookupUnavailableException());

                String request = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted("lookup-unavailable-" + UUID.randomUUID());

                ResponseEntity<String> response = postTransfer(request);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

                Long transferCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM transfers",
                                Long.class);

                Long sagaCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM saga_state",
                                Long.class);

                Long outboxCount = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM outbox_events",
                                Long.class);

                assertThat(transferCount).isZero();
                assertThat(sagaCount).isZero();
                assertThat(outboxCount).isZero();
        }

        @Test
        void shouldExposeCustomerApiOnlyInOpenApiDocument() throws Exception {
                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth("customer-test-token");

                ResponseEntity<String> response = restTemplate.exchange(
                                "http://localhost:" + port + "/v3/api-docs",
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode openApi = objectMapper.readTree(response.getBody());
                JsonNode paths = openApi.path("paths");

                assertThat(paths.has("/api/v1/transfers")).isTrue();
                assertThat(paths.has("/api/v1/transfers/{id}")).isTrue();
                assertThat(paths.has("/api/v1/recipients/{accountNumber}")).isTrue();

                assertThat(paths.has("/internal/transfers")).isFalse();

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
                                "http://localhost:" + port + "/v3/api-docs",
                                String.class);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        private UUID createTransfer(String token, String idempotencyPrefix) {
                String request = """
                                {
                                  "amount": 1500.00,
                                  "currency": "TRY",
                                  "sourceBank": "BANK_A",
                                  "destinationBank": "BANK_B",
                                  "fromAccountId": "11111111-1111-1111-1111-111111111111",
                                  "toAccountNumber": "BANK-B-RECIPIENT-001",
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(idempotencyPrefix + UUID.randomUUID());

                ResponseEntity<String> response = postTransfer(request, token);

                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);

                return UUID.fromString(
                                JsonPath.parse(response.getBody())
                                                .read("$.transferId", String.class));
        }

        private ResponseEntity<String> postTransfer(String body) {
                return postTransfer(body, "customer-test-token");
        }

        private ResponseEntity<String> postTransfer(String body, String token) {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.setBearerAuth(token);

                return restTemplate.postForEntity(
                                "http://localhost:" + port + "/api/v1/transfers",
                                new HttpEntity<>(body, headers),
                                String.class);
        }

        private ResponseEntity<String> getTransfer(UUID transferId, String token) {
                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);

                return restTemplate.exchange(
                                "http://localhost:" + port + "/api/v1/transfers/" + transferId,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        private ResponseEntity<String> getTransfers(
                        String token,
                        int page,
                        int size) {

                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);

                return restTemplate.exchange(
                                "http://localhost:" + port
                                                + "/api/v1/transfers?page=" + page
                                                + "&size=" + size,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        private ResponseEntity<String> getRecipient(
                        String accountNumber,
                        String token) {

                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);

                return restTemplate.exchange(
                                "http://localhost:" + port
                                                + "/api/v1/recipients/" + accountNumber,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        private ResponseEntity<String> getRecipient(
                        String accountNumber,
                        String token,
                        String bank) {

                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);

                return restTemplate.exchange(
                                "http://localhost:" + port
                                                + "/api/v1/recipients/" + accountNumber
                                                + "?bank=" + bank,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        @Test
        void shouldReturnDashboardSummaryForAuthenticatedCustomer() throws Exception {
                // Day 1: 1 COMPLETED transfer
                UUID transferCompleted = createTransfer(
                                "customer-test-token",
                                "dashboard-completed-");

                // Day 2: 1 CREDIT_FAILED transfer
                UUID transferCreditFailed = createTransfer(
                                "customer-test-token",
                                "dashboard-credit-failed-");

                // Day 2: 1 COMPENSATED transfer
                UUID transferCompensated = createTransfer(
                                "customer-test-token",
                                "dashboard-compensated-");

                // Day 3: 1 PENDING transfer
                UUID transferPending = createTransfer(
                                "customer-test-token",
                                "dashboard-pending-");

                // Another customer's transfer (should NOT be counted)
                createTransfer(
                                "another-customer-test-token",
                                "dashboard-other-");

                // Set specific dates via direct DB updates
                jdbcTemplate.update(
                                "UPDATE transfers SET created_at = ? WHERE id = ?",
                                java.sql.Timestamp.from(java.time.Instant.parse("2026-10-20T10:00:00Z")),
                                transferCompleted);

                jdbcTemplate.update(
                                "UPDATE transfers SET created_at = ? WHERE id = ?",
                                java.sql.Timestamp.from(java.time.Instant.parse("2026-10-21T10:00:00Z")),
                                transferCreditFailed);

                jdbcTemplate.update(
                                "UPDATE transfers SET created_at = ? WHERE id = ?",
                                java.sql.Timestamp.from(java.time.Instant.parse("2026-10-21T11:00:00Z")),
                                transferCompensated);

                jdbcTemplate.update(
                                "UPDATE transfers SET created_at = ? WHERE id = ?",
                                java.sql.Timestamp.from(java.time.Instant.parse("2026-10-22T10:00:00Z")),
                                transferPending);

                // Update statuses via saga or direct status column
                // transferCompleted stays as initial DEBIT_REQUESTED -> we need COMPLETED
                // Let's just set statuses directly in DB for test purposes
                jdbcTemplate.update(
                                "UPDATE transfers SET status = 'COMPLETED' WHERE id = ?",
                                transferCompleted);
                jdbcTemplate.update(
                                "UPDATE transfers SET status = 'CREDIT_FAILED' WHERE id = ?",
                                transferCreditFailed);
                jdbcTemplate.update(
                                "UPDATE transfers SET status = 'COMPENSATED' WHERE id = ?",
                                transferCompensated);
                // transferPending stays as DEBIT_REQUESTED (in progress)

                LocalDate fromDate = LocalDate.of(2026, 10, 20);
                LocalDate toDate = LocalDate.of(2026, 10, 22);

                ResponseEntity<String> response = getDashboardSummary(
                                "customer-test-token",
                                fromDate,
                                toDate);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode body = objectMapper.readTree(response.getBody());

                // Totals
                JsonNode totals = body.path("totals");
                assertThat(totals.path("totalTransfers").asLong()).isEqualTo(4);
                assertThat(totals.path("completedTransfers").asLong()).isEqualTo(1);
                assertThat(totals.path("unsuccessfulTransfers").asLong()).isEqualTo(2);
                assertThat(totals.path("inProgressTransfers").asLong()).isEqualTo(1);

                // Daily list
                JsonNode daily = body.path("daily");
                assertThat(daily).hasSize(3);

                // Day 1 (2026-10-20): 1 COMPLETED
                JsonNode day1 = daily.get(0);
                assertThat(day1.path("transferDate").asText()).isEqualTo("2026-10-20");
                assertThat(day1.path("totalTransfers").asLong()).isEqualTo(1);
                assertThat(day1.path("completedTransfers").asLong()).isEqualTo(1);
                assertThat(day1.path("unsuccessfulTransfers").asLong()).isZero();
                assertThat(day1.path("inProgressTransfers").asLong()).isZero();

                // Day 2 (2026-10-21): 1 CREDIT_FAILED + 1 COMPENSATED = 2 unsuccessful
                JsonNode day2 = daily.get(1);
                assertThat(day2.path("transferDate").asText()).isEqualTo("2026-10-21");
                assertThat(day2.path("totalTransfers").asLong()).isEqualTo(2);
                assertThat(day2.path("completedTransfers").asLong()).isZero();
                assertThat(day2.path("unsuccessfulTransfers").asLong()).isEqualTo(2);
                assertThat(day2.path("inProgressTransfers").asLong()).isZero();

                // Day 3 (2026-10-22): 1 PENDING (DEBIT_REQUESTED = in progress)
                JsonNode day3 = daily.get(2);
                assertThat(day3.path("transferDate").asText()).isEqualTo("2026-10-22");
                assertThat(day3.path("totalTransfers").asLong()).isEqualTo(1);
                assertThat(day3.path("completedTransfers").asLong()).isZero();
                assertThat(day3.path("unsuccessfulTransfers").asLong()).isZero();
                assertThat(day3.path("inProgressTransfers").asLong()).isEqualTo(1);

                assertThat(body.path("fromDate").asText()).isEqualTo("2026-10-20");
                assertThat(body.path("toDate").asText()).isEqualTo("2026-10-22");
        }

        @Test
        void shouldRejectDashboardSummaryWhenFromDateAfterToDate() {
                ResponseEntity<String> response = getDashboardSummary(
                                "customer-test-token",
                                LocalDate.of(2026, 10, 22),
                                LocalDate.of(2026, 10, 20));

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void shouldRejectOperationsUserFromDashboardSummary() {
                ResponseEntity<String> response = getDashboardSummary(
                                "operations-test-token",
                                LocalDate.of(2026, 10, 20),
                                LocalDate.of(2026, 10, 22));

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void shouldReturnTransferTraceForOperationsWithoutSensitiveFields()
                        throws Exception {

                String idempotencyKey = "trace-" + UUID.randomUUID();

                String request = """
                        {
                          "amount": 1500.00,
                          "currency": "TRY",
                          "sourceBank": "BANK_A",
                          "destinationBank": "BANK_B",
                          "fromAccountId": "11111111-1111-1111-1111-111111111111",
                          "toAccountNumber": "BANK-B-RECIPIENT-001",
                          "idempotencyKey": "%s"
                        }
                        """.formatted(idempotencyKey);

                ResponseEntity<String> created = postTransfer(request);

                assertThat(created.getStatusCode())
                                .isEqualTo(HttpStatus.CREATED);

                JsonNode createdBody = objectMapper.readTree(created.getBody());

                UUID transferId = UUID.fromString(
                                createdBody.path("transferId").asText());

                ResponseEntity<String> trace = getTransferTrace(
                                "operations-test-token",
                                transferId);

                assertThat(trace.getStatusCode())
                                .isEqualTo(HttpStatus.OK);

                JsonNode body = objectMapper.readTree(trace.getBody());

                assertThat(body.path("transfer").path("transferId").asText())
                                .isEqualTo(transferId.toString());

                assertThat(body.path("transfer").path("status").asText())
                                .isEqualTo("DEBIT_REQUESTED");

                assertThat(body.path("saga").path("currentStep").asText())
                                .isEqualTo("DEBIT");

                assertThat(body.path("lifecycleEvents").isArray())
                                .isTrue();

                assertThat(body.path("lifecycleEvents").toString())
                                .contains("TRANSFER_STARTED")
                                .contains("DEBIT_REQUESTED");

                assertThat(body.path("outboxEvents").isArray())
                                .isTrue();

                assertThat(body.path("outboxEvents").size())
                                .isGreaterThanOrEqualTo(1);

                assertThat(trace.getBody())
                                .doesNotContain("ownerSubject")
                                .doesNotContain("idempotencyKey")
                                .doesNotContain("fromAccountId")
                                .doesNotContain("toAccountId")
                                .doesNotContain("\"payload\"");
        }

        @Test
        void shouldRejectCustomerFromTransferTrace() throws Exception {

                ResponseEntity<String> created = postTransfer("""
                        {
                          "amount": 100.00,
                          "currency": "TRY",
                          "sourceBank": "BANK_A",
                          "destinationBank": "BANK_B",
                          "fromAccountId": "11111111-1111-1111-1111-111111111111",
                          "toAccountNumber": "BANK-B-RECIPIENT-001",
                          "idempotencyKey": "trace-security-test"
                        }
                        """);

                UUID transferId = UUID.fromString(
                                objectMapper.readTree(created.getBody())
                                                .path("transferId").asText());

                ResponseEntity<String> response = getTransferTrace(
                                "customer-test-token",
                                transferId);

                assertThat(response.getStatusCode())
                                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        private ResponseEntity<String> getDashboardSummary(
                        String token,
                        LocalDate fromDate,
                        LocalDate toDate) {

                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);

                return restTemplate.exchange(
                                "http://localhost:" + port
                                                + "/api/v1/transfers/dashboard/summary"
                                                + "?fromDate=" + fromDate
                                                + "&toDate=" + toDate,
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }

        private ResponseEntity<String> getTransferTrace(
                        String token,
                        UUID transferId) {

                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);

                return restTemplate.exchange(
                                "http://localhost:" + port
                                                + "/api/v1/platform/transfers/"
                                                + transferId
                                                + "/trace",
                                HttpMethod.GET,
                                new HttpEntity<>(headers),
                                String.class);
        }
}

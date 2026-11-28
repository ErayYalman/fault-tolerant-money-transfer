package com.fintech.transfer.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.fintech.transfer.application.exception.RecipientLookupUnavailableException;

class PaymentARecipientAccountClientTest {

    private static final String BASE_URL = "http://localhost:8081";

    private static final String ACCOUNT_NUMBER =
            "BANK-A-RECIPIENT-001";

    private static final String ACCOUNT_ID =
            "11111111-1111-1111-1111-111111111111";

    private MockRestServiceServer mockServer;

    private PaymentARecipientAccountClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();

        mockServer = MockRestServiceServer.bindTo(builder).build();

        client = new PaymentARecipientAccountClient(
                builder,
                BASE_URL);
    }

    @Test
    void shouldReturnRecipientAccountWhenAccountExists() {

        mockServer.expect(requestTo(
                        BASE_URL + "/internal/recipient-accounts/" + ACCOUNT_NUMBER))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        """
                          {
                            "accountId": "%s",
                            "accountNumber": "%s",
                            "currency": "TRY",
                            "status": "ACTIVE"
                          }
                          """.formatted(ACCOUNT_ID, ACCOUNT_NUMBER),
                        MediaType.APPLICATION_JSON));

        var result = client.findByAccountNumber(ACCOUNT_NUMBER);

        assertThat(result).isPresent();

        var account = result.orElseThrow();

        assertThat(account.accountId().toString()).isEqualTo(ACCOUNT_ID);
        assertThat(account.accountNumber()).isEqualTo(ACCOUNT_NUMBER);
        assertThat(account.currency()).isEqualTo("TRY");
        assertThat(account.status()).isEqualTo("ACTIVE");

        mockServer.verify();
    }

    @Test
    void shouldReturnEmptyWhenAccountDoesNotExist() {

        mockServer.expect(requestTo(
                        BASE_URL + "/internal/recipient-accounts/" + ACCOUNT_NUMBER))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        var result = client.findByAccountNumber(ACCOUNT_NUMBER);

        assertThat(result).isEmpty();

        mockServer.verify();
    }

    @Test
    void shouldThrowWhenPaymentAIsUnavailable() {

        mockServer.expect(requestTo(
                        BASE_URL + "/internal/recipient-accounts/" + ACCOUNT_NUMBER))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() ->
                client.findByAccountNumber(ACCOUNT_NUMBER))
                .isInstanceOf(RecipientLookupUnavailableException.class);

        mockServer.verify();
    }

    @Test
    void shouldThrowWhenResponseBodyIsEmpty() {

        mockServer.expect(requestTo(
                        BASE_URL + "/internal/recipient-accounts/" + ACCOUNT_NUMBER))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());

        assertThatThrownBy(() ->
                client.findByAccountNumber(ACCOUNT_NUMBER))
                .isInstanceOf(RecipientLookupUnavailableException.class);

        mockServer.verify();
    }
}

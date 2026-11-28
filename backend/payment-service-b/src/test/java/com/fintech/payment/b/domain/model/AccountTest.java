package com.fintech.payment.b.domain.model;

import com.fintech.payment.b.domain.exception.AccountNotActiveException;
import com.fintech.payment.b.domain.exception.CurrencyMismatchException;
import com.fintech.payment.b.domain.exception.InsufficientFundsException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountTest {

    private static final Instant INITIAL_AT =
            Instant.parse("2026-10-20T09:00:00Z");

    private static final Instant CREDIT_AT =
            Instant.parse("2026-10-20T09:00:05Z");

    private Account account(
            BigDecimal balance,
            AccountStatus status
    ) {
        return Account.rehydrate(
                UUID.randomUUID(),
                "BANK-B-001",
                "test-owner-subject",
                balance,
                "TRY",
                status,
                0L,
                INITIAL_AT
        );
    }

    @Test
    void shouldCreditBalanceAndReturnBeforeAndAfterValues() {
        Account account = account(
                new BigDecimal("75.00"),
                AccountStatus.ACTIVE
        );

        Account.CreditResult result = account.credit(
                new BigDecimal("25.00"),
                "TRY",
                CREDIT_AT
        );

        assertMoney("75.00", result.balanceBefore());
        assertMoney("100.00", result.balanceAfter());
        assertMoney("100.00", account.getBalance());
        assertEquals(CREDIT_AT, account.getUpdatedAt());
    }

    @Test
    void shouldRejectCreditWhenAccountIsFrozen() {
        Account account = account(
                new BigDecimal("75.00"),
                AccountStatus.FROZEN
        );

        assertThrows(
                AccountNotActiveException.class,
                () -> account.credit(
                        new BigDecimal("25.00"),
                        "TRY",
                        CREDIT_AT
                )
        );

        assertMoney("75.00", account.getBalance());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void shouldRejectCreditWhenCurrencyDoesNotMatch() {
        Account account = account(
                new BigDecimal("75.00"),
                AccountStatus.ACTIVE
        );

        assertThrows(
                CurrencyMismatchException.class,
                () -> account.credit(
                        new BigDecimal("25.00"),
                        "USD",
                        CREDIT_AT
                )
        );

        assertMoney("75.00", account.getBalance());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void shouldRejectNonPositiveCreditAmount() {
        Account account = account(
                new BigDecimal("75.00"),
                AccountStatus.ACTIVE
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> account.credit(
                        BigDecimal.ZERO,
                        "TRY",
                        CREDIT_AT
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> account.credit(
                        new BigDecimal("-1.00"),
                        "TRY",
                        CREDIT_AT
                )
        );

        assertMoney("75.00", account.getBalance());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void shouldNormalizeCurrencyBeforeComparing() {
        Account account = Account.rehydrate(
                UUID.randomUUID(),
                "BANK-B-002",
                "test-owner-subject",
                new BigDecimal("75.00"),
                "try",
                AccountStatus.ACTIVE,
                0L,
                INITIAL_AT
        );

        account.credit(
                new BigDecimal("5.00"),
                " TRY ",
                CREDIT_AT
        );

        assertEquals("TRY", account.getCurrency());
        assertMoney("80.00", account.getBalance());
    }

    @Test
    void shouldDebitBalanceAndReturnBeforeAndAfterValues() {
        Account account = account(
                new BigDecimal("100.00"),
                AccountStatus.ACTIVE
        );

        Account.DebitResult result = account.debit(
                new BigDecimal("25.00"),
                "TRY",
                CREDIT_AT
        );

        assertMoney("100.00", result.balanceBefore());
        assertMoney("75.00", result.balanceAfter());
        assertMoney("75.00", account.getBalance());
        assertEquals(CREDIT_AT, account.getUpdatedAt());
    }

    @Test
    void shouldRejectDebitWhenBalanceIsInsufficient() {
        Account account = account(
                new BigDecimal("10.00"),
                AccountStatus.ACTIVE
        );

        assertThrows(
                InsufficientFundsException.class,
                () -> account.debit(
                        new BigDecimal("20.00"),
                        "TRY",
                        CREDIT_AT
                )
        );

        assertMoney("10.00", account.getBalance());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void shouldRejectDebitWhenAccountIsFrozen() {
        Account account = account(
                new BigDecimal("100.00"),
                AccountStatus.FROZEN
        );

        assertThrows(
                AccountNotActiveException.class,
                () -> account.debit(
                        new BigDecimal("25.00"),
                        "TRY",
                        CREDIT_AT
                )
        );

        assertMoney("100.00", account.getBalance());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void shouldReverseDebitAndIncreaseBalance() {
        Account account = account(
                new BigDecimal("75.00"),
                AccountStatus.ACTIVE
        );

        Account.ReversalResult result = account.reverseDebit(
                new BigDecimal("25.00"),
                "TRY",
                CREDIT_AT
        );

        assertMoney("75.00", result.balanceBefore());
        assertMoney("100.00", result.balanceAfter());
        assertMoney("100.00", account.getBalance());
        assertEquals(CREDIT_AT, account.getUpdatedAt());
    }

    @Test
    void shouldReverseDebitEvenWhenAccountIsFrozen() {
        Account account = account(
                new BigDecimal("75.00"),
                AccountStatus.FROZEN
        );

        Account.ReversalResult result = account.reverseDebit(
                new BigDecimal("25.00"),
                "TRY",
                CREDIT_AT
        );

        assertMoney("75.00", result.balanceBefore());
        assertMoney("100.00", result.balanceAfter());
        assertMoney("100.00", account.getBalance());
        assertEquals(AccountStatus.FROZEN, account.getStatus());
    }

    @Test
    void shouldRejectDebitWhenCurrencyDoesNotMatch() {
        Account account = account(
                new BigDecimal("100.00"),
                AccountStatus.ACTIVE
        );

        assertThrows(
                CurrencyMismatchException.class,
                () -> account.debit(
                        new BigDecimal("25.00"),
                        "USD",
                        CREDIT_AT
                )
        );

        assertMoney("100.00", account.getBalance());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void shouldRejectNonPositiveDebitAmount() {
        Account account = account(
                new BigDecimal("100.00"),
                AccountStatus.ACTIVE
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> account.debit(
                        BigDecimal.ZERO,
                        "TRY",
                        CREDIT_AT
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> account.debit(
                        new BigDecimal("-1.00"),
                        "TRY",
                        CREDIT_AT
                )
        );

        assertMoney("100.00", account.getBalance());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void shouldOpenAccountWithZeroBalanceAndActiveStatus() {
        Account account = Account.open(
                UUID.randomUUID(),
                "BANKB-1234567890ABCDEF1234567890ABCDEF",
                "customer-subject",
                "try",
                INITIAL_AT
        );

        assertEquals(
                "BANKB-1234567890ABCDEF1234567890ABCDEF",
                account.getAccountNumber()
        );

        assertEquals("customer-subject", account.getOwnerSubject());
        assertMoney("0.00", account.getBalance());
        assertEquals("TRY", account.getCurrency());
        assertEquals(AccountStatus.ACTIVE, account.getStatus());
        assertEquals(0L, account.getVersion());
        assertEquals(INITIAL_AT, account.getUpdatedAt());
    }

    @Test
    void isOwnedByShouldReturnTrueForSameOwner() {
        Account account = account(
                new BigDecimal("100.00"),
                AccountStatus.ACTIVE
        );

        assertTrue(account.isOwnedBy("test-owner-subject"));
    }

    @Test
    void isOwnedByShouldReturnFalseForDifferentOwner() {
        Account account = account(
                new BigDecimal("100.00"),
                AccountStatus.ACTIVE
        );

        assertFalse(account.isOwnedBy("other-owner-subject"));
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected monetary amount: " + expected
        );
    }
}
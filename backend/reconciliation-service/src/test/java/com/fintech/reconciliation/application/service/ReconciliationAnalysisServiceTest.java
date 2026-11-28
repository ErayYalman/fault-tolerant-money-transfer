package com.fintech.reconciliation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fintech.reconciliation.domain.model.AnomalyScoringResult;
import com.fintech.reconciliation.domain.model.LedgerEntryRecord;
import com.fintech.reconciliation.domain.model.ReconciliationDiscrepancy;
import com.fintech.reconciliation.domain.model.TransferRecord;
import com.fintech.reconciliation.domain.port.out.PaymentALedgerDataProvider;
import com.fintech.reconciliation.domain.port.out.PaymentBLedgerDataProvider;
import com.fintech.reconciliation.domain.port.out.TransferDataProvider;

@ExtendWith(MockitoExtension.class)
class ReconciliationAnalysisServiceTest {

    private static final Instant FROM =
            Instant.parse("2026-10-20T10:00:00Z");

    private static final Instant TO =
            Instant.parse("2026-10-21T00:00:00Z");

    @Mock
    private TransferDataProvider transferDataProvider;

    @Mock
    private PaymentALedgerDataProvider paymentALedgerDataProvider;

    @Mock
    private PaymentBLedgerDataProvider paymentBLedgerDataProvider;

    @Mock
    private ReconciliationRuleEngine ruleEngine;

    @Mock
    private TransferAnomalyScoringService anomalyScoringService;

    private ReconciliationAnalysisService service;

    @BeforeEach
    void setUp() {
        service = new ReconciliationAnalysisService(
                transferDataProvider,
                paymentALedgerDataProvider,
                paymentBLedgerDataProvider,
                ruleEngine,
                anomalyScoringService);
    }

    @Test
    void shouldLoadOneHourOfLedgerHistoryFromBothBanks() {
        List<TransferRecord> transfers = List.of();

        List<LedgerEntryRecord> bankAEntries = List.of();
        List<LedgerEntryRecord> bankBEntries = List.of();

        Instant ledgerFrom = FROM.minus(Duration.ofHours(1));

        when(transferDataProvider.findTransfers(FROM, TO))
                .thenReturn(transfers);

        when(paymentALedgerDataProvider.findLedgerEntries(
                ledgerFrom,
                TO))
                .thenReturn(bankAEntries);

        when(paymentBLedgerDataProvider.findLedgerEntries(
                ledgerFrom,
                TO))
                .thenReturn(bankBEntries);

        when(ruleEngine.evaluate(
                transfers,
                bankAEntries,
                bankBEntries))
                .thenReturn(List.<ReconciliationDiscrepancy>of());

        when(anomalyScoringService.scoreEligibleTransfers(
                eq(transfers),
                eq(bankAEntries),
                eq(bankBEntries),
                any(Instant.class)))
                .thenReturn(AnomalyScoringResult.notRequired());

        var result = service.analyze(FROM, TO);

        assertThat(result.transfersChecked()).isZero();

        verify(paymentALedgerDataProvider)
                .findLedgerEntries(ledgerFrom, TO);

        verify(paymentBLedgerDataProvider)
                .findLedgerEntries(ledgerFrom, TO);

        verify(anomalyScoringService)
                .scoreEligibleTransfers(
                        eq(transfers),
                        eq(bankAEntries),
                        eq(bankBEntries),
                        any(Instant.class));
    }
}

package com.fintech.reconciliation.application.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.fintech.reconciliation.domain.model.BankCode;
import com.fintech.reconciliation.domain.model.DiscrepancyCode;
import com.fintech.reconciliation.domain.model.LedgerEntryRecord;
import com.fintech.reconciliation.domain.model.ReconciliationDiscrepancy;
import com.fintech.reconciliation.domain.model.TransferRecord;

@Component
public class ReconciliationRuleEngine {

    private static final String COMPLETED = "COMPLETED";
    private static final String DEBIT = "DEBIT";
    private static final String REVERSAL = "REVERSAL";
    private static final String CREDIT = "CREDIT";

    public List<ReconciliationDiscrepancy> evaluate(
            List<TransferRecord> transfers,
            List<LedgerEntryRecord> bankALedger,
            List<LedgerEntryRecord> bankBLedger) {

        Objects.requireNonNull(transfers, "transfers must not be null");
        Objects.requireNonNull(bankALedger, "bankALedger must not be null");
        Objects.requireNonNull(bankBLedger, "bankBLedger must not be null");

        Map<UUID, List<LedgerEntryRecord>> bankAByCorrelation =
                groupByCorrelationId(bankALedger);

        Map<UUID, List<LedgerEntryRecord>> bankBByCorrelation =
                groupByCorrelationId(bankBLedger);

        List<ReconciliationDiscrepancy> discrepancies = new ArrayList<>();

        for (TransferRecord transfer : transfers) {
            UUID correlationId = transfer.correlationId();

            List<LedgerEntryRecord> sourceEntries = entriesForBank(
                    transfer.sourceBank(),
                    correlationId,
                    bankAByCorrelation,
                    bankBByCorrelation);

            List<LedgerEntryRecord> destinationEntries = entriesForBank(
                    transfer.destinationBank(),
                    correlationId,
                    bankAByCorrelation,
                    bankBByCorrelation);

            detectMissingCredit(
                    transfer,
                    sourceEntries,
                    destinationEntries,
                    discrepancies);

            detectAmountMismatch(
                    transfer,
                    sourceEntries,
                    destinationEntries,
                    discrepancies);

            detectStatusMismatch(
                    transfer,
                    sourceEntries,
                    destinationEntries,
                    discrepancies);
        }

        return List.copyOf(discrepancies);
    }

    private Map<UUID, List<LedgerEntryRecord>> groupByCorrelationId(
            List<LedgerEntryRecord> entries) {

        return entries.stream().collect(
                Collectors.groupingBy(LedgerEntryRecord::correlationId));
    }

    private List<LedgerEntryRecord> entriesForBank(
            BankCode bankCode,
            UUID correlationId,
            Map<UUID, List<LedgerEntryRecord>> bankAByCorrelation,
            Map<UUID, List<LedgerEntryRecord>> bankBByCorrelation) {

        Map<UUID, List<LedgerEntryRecord>> entriesByCorrelation =
                switch (bankCode) {
                    case BANK_A -> bankAByCorrelation;
                    case BANK_B -> bankBByCorrelation;
                };

        return entriesByCorrelation.getOrDefault(correlationId, List.of());
    }

    private void detectMissingCredit(
            TransferRecord transfer,
            List<LedgerEntryRecord> sourceEntries,
            List<LedgerEntryRecord> destinationEntries,
            List<ReconciliationDiscrepancy> discrepancies) {

        boolean completedDebit = sourceEntries.stream()
                .anyMatch(entry -> DEBIT.equals(entry.entryType())
                        && COMPLETED.equals(entry.status()));

        boolean completedCredit = destinationEntries.stream()
                .anyMatch(entry -> CREDIT.equals(entry.entryType())
                        && COMPLETED.equals(entry.status()));

        boolean completedReversal = sourceEntries.stream()
                .anyMatch(entry -> REVERSAL.equals(entry.entryType())
                        && COMPLETED.equals(entry.status()));

        if (completedDebit && !completedCredit && !completedReversal) {
            discrepancies.add(new ReconciliationDiscrepancy(
                    transfer.transferId(),
                    transfer.correlationId(),
                    DiscrepancyCode.MISSING_CREDIT,
                    Map.of(
                            "reason",
                            "A completed debit exists in the source bank "
                                    + "without a completed credit in the destination "
                                    + "bank or a completed reversal in the source bank.",
                            "sourceBank",
                            transfer.sourceBank().name(),
                            "destinationBank",
                            transfer.destinationBank().name(),
                            "transferStatus",
                            transfer.status(),
                            "debitAmount",
                            sourceEntries.stream()
                                    .filter(entry -> DEBIT.equals(entry.entryType()))
                                    .map(entry -> entry.amount().toPlainString())
                                    .collect(Collectors.joining(", ")))));
        }
    }

    private void detectAmountMismatch(
            TransferRecord transfer,
            List<LedgerEntryRecord> sourceEntries,
            List<LedgerEntryRecord> destinationEntries,
            List<ReconciliationDiscrepancy> discrepancies) {

        BigDecimal expectedAmount = transfer.amount();

        List<String> sourceMismatches = sourceEntries.stream()
                .filter(entry -> DEBIT.equals(entry.entryType())
                        || REVERSAL.equals(entry.entryType()))
                .filter(entry -> entry.amount().compareTo(expectedAmount) != 0)
                .map(entry -> entry.entryType() + "=" + entry.amount().toPlainString())
                .sorted()
                .toList();

        List<String> destinationMismatches = destinationEntries.stream()
                .filter(entry -> CREDIT.equals(entry.entryType()))
                .filter(entry -> entry.amount().compareTo(expectedAmount) != 0)
                .map(entry -> entry.entryType() + "=" + entry.amount().toPlainString())
                .sorted()
                .toList();

        if (!sourceMismatches.isEmpty() || !destinationMismatches.isEmpty()) {
            Map<String, String> details = new LinkedHashMap<>();

            details.put("expectedTransferAmount", expectedAmount.toPlainString());
            details.put("sourceBank", transfer.sourceBank().name());
            details.put("destinationBank", transfer.destinationBank().name());

            if (!sourceMismatches.isEmpty()) {
                details.put(
                        "sourceBankAmountMismatches",
                        String.join(", ", sourceMismatches));
            }

            if (!destinationMismatches.isEmpty()) {
                details.put(
                        "destinationBankAmountMismatches",
                        String.join(", ", destinationMismatches));
            }

            discrepancies.add(new ReconciliationDiscrepancy(
                    transfer.transferId(),
                    transfer.correlationId(),
                    DiscrepancyCode.AMOUNT_MISMATCH,
                    details));
        }
    }

    private void detectStatusMismatch(
            TransferRecord transfer,
            List<LedgerEntryRecord> sourceEntries,
            List<LedgerEntryRecord> destinationEntries,
            List<ReconciliationDiscrepancy> discrepancies) {

        boolean hasDebit = hasType(sourceEntries, DEBIT);
        boolean hasReversal = hasType(sourceEntries, REVERSAL);
        boolean hasCredit = hasType(destinationEntries, CREDIT);

        boolean unexpectedSourceEntry = sourceEntries.stream()
                .anyMatch(entry -> !DEBIT.equals(entry.entryType())
                        && !REVERSAL.equals(entry.entryType()));

        boolean unexpectedDestinationEntry = destinationEntries.stream()
                .anyMatch(entry -> !CREDIT.equals(entry.entryType()));

        boolean nonCompletedLedgerEntry =
                sourceEntries.stream().anyMatch(entry -> !COMPLETED.equals(entry.status()))
                        || destinationEntries.stream()
                                .anyMatch(entry -> !COMPLETED.equals(entry.status()));

        boolean ledgerTransferIdMismatch =
                sourceEntries.stream().anyMatch(
                        entry -> !transfer.transferId().equals(entry.transferId()))
                        || destinationEntries.stream().anyMatch(
                                entry -> !transfer.transferId().equals(entry.transferId()));

        boolean duplicateEntryType =
                countType(sourceEntries, DEBIT) > 1
                        || countType(sourceEntries, REVERSAL) > 1
                        || countType(destinationEntries, CREDIT) > 1;

        boolean lifecycleMismatch = switch (transfer.status()) {
            case "PENDING", "DEBIT_REQUESTED" ->
                !sourceEntries.isEmpty() || !destinationEntries.isEmpty();

            case "DEBIT_FAILED" ->
                !sourceEntries.isEmpty() || !destinationEntries.isEmpty();

            case "DEBIT_COMPLETED", "CREDIT_REQUESTED", "CREDIT_FAILED" ->
                !hasDebit || hasReversal || hasCredit;

            case "COMPENSATING" ->
                !hasDebit || hasCredit;

            case "COMPENSATED" ->
                !hasDebit || !hasReversal || hasCredit;

            case "COMPLETED" ->
                !hasDebit || !hasCredit || hasReversal;

            default -> true;
        };

        if (unexpectedSourceEntry
                || unexpectedDestinationEntry
                || nonCompletedLedgerEntry
                || ledgerTransferIdMismatch
                || duplicateEntryType
                || lifecycleMismatch) {

            discrepancies.add(new ReconciliationDiscrepancy(
                    transfer.transferId(),
                    transfer.correlationId(),
                    DiscrepancyCode.STATUS_MISMATCH,
                    Map.of(
                            "transferStatus",
                            transfer.status(),
                            "sourceBank",
                            transfer.sourceBank().name(),
                            "destinationBank",
                            transfer.destinationBank().name(),
                            "sourceBankEntries",
                            describeEntries(sourceEntries),
                            "destinationBankEntries",
                            describeEntries(destinationEntries),
                            "ledgerTransferIdMismatch",
                            Boolean.toString(ledgerTransferIdMismatch))));
        }
    }

    private boolean hasType(
            List<LedgerEntryRecord> entries,
            String entryType) {

        return entries.stream()
                .anyMatch(entry -> entryType.equals(entry.entryType()));
    }

    private long countType(
            List<LedgerEntryRecord> entries,
            String entryType) {

        return entries.stream()
                .filter(entry -> entryType.equals(entry.entryType()))
                .count();
    }

    private String describeEntries(List<LedgerEntryRecord> entries) {
        if (entries.isEmpty()) {
            return "<none>";
        }

        return entries.stream()
                .map(entry -> entry.entryType()
                        + ":" + entry.status()
                        + ":transferId=" + entry.transferId())
                .sorted(Comparator.naturalOrder())
                .collect(Collectors.joining(", "));
    }
}

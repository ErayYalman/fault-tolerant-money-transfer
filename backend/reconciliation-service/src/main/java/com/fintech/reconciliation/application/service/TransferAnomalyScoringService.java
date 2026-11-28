package com.fintech.reconciliation.application.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fintech.reconciliation.domain.model.AnomalyFeatures;
import com.fintech.reconciliation.domain.model.AnomalyPrediction;
import com.fintech.reconciliation.domain.model.AnomalyScoreRecord;
import com.fintech.reconciliation.domain.model.AnomalyScoringResult;
import com.fintech.reconciliation.domain.model.AnomalyTransferDetails;
import com.fintech.reconciliation.domain.model.BankCode;
import com.fintech.reconciliation.domain.model.LedgerEntryRecord;
import com.fintech.reconciliation.domain.model.TransferRecord;
import com.fintech.reconciliation.domain.port.out.AnomalyScoringProvider;

@Service
public class TransferAnomalyScoringService {

    private static final Logger log =
            LoggerFactory.getLogger(TransferAnomalyScoringService.class);

    private static final String DEBIT = "DEBIT";
    private static final String COMPLETED = "COMPLETED";

    private final AnomalyScoringProvider scoringProvider;

    public TransferAnomalyScoringService(
            AnomalyScoringProvider scoringProvider) {
        this.scoringProvider = scoringProvider;
    }

    public AnomalyScoringResult scoreEligibleTransfers(
            List<TransferRecord> transfers,
            List<LedgerEntryRecord> bankALedger,
            List<LedgerEntryRecord> bankBLedger,
            Instant scoredAt) {

        Map<BankCode, List<LedgerEntryRecord>> completedDebitsByBank =
                new EnumMap<>(BankCode.class);

        completedDebitsByBank.put(
                BankCode.BANK_A,
                findCompletedDebits(bankALedger));

        completedDebitsByBank.put(
                BankCode.BANK_B,
                findCompletedDebits(bankBLedger));

        Map<BankCode, Map<UUID, List<LedgerEntryRecord>>>
                debitEntriesByBankAndCorrelation =
                new EnumMap<>(BankCode.class);

        for (BankCode bankCode : BankCode.values()) {
            Map<UUID, List<LedgerEntryRecord>> groupedDebits =
                    completedDebitsByBank.get(bankCode)
                            .stream()
                            .collect(Collectors.groupingBy(
                                    LedgerEntryRecord::correlationId));

            debitEntriesByBankAndCorrelation.put(
                    bankCode,
                    groupedDebits);
        }

        List<AnomalyScoreRecord> scores = new ArrayList<>();

        int attemptedCount = 0;
        int failedCount = 0;

        RuntimeException firstFailure = null;

        for (TransferRecord transfer : transfers) {

            BankCode sourceBank = transfer.sourceBank();

            List<LedgerEntryRecord> sourceBankDebits =
                    completedDebitsByBank.get(sourceBank);

            Map<UUID, List<LedgerEntryRecord>> debitsByCorrelation =
                    debitEntriesByBankAndCorrelation.get(sourceBank);

            List<LedgerEntryRecord> matchingDebits =
                    debitsByCorrelation.getOrDefault(
                            transfer.correlationId(),
                            List.of());

            Optional<AnomalyFeatures> optionalFeatures = buildFeatures(
                    transfer,
                    matchingDebits,
                    sourceBankDebits);

            if (optionalFeatures.isEmpty()) {
                continue;
            }

            attemptedCount++;

            try {
                AnomalyPrediction prediction =
                        scoringProvider.score(optionalFeatures.get());

                scores.add(new AnomalyScoreRecord(
                        transfer.transferId(),
                        transfer.correlationId(),
                        prediction.anomalyScore(),
                        prediction.modelVersion(),
                        prediction.isAnomaly(),
                        scoredAt,
                        toTransferDetails(transfer),
                        optionalFeatures.get(),
                        prediction.anomalyScoreThreshold()));

            } catch (RuntimeException exception) {
                failedCount++;

                if (firstFailure == null) {
                    firstFailure = exception;
                }
            }
        }

        String errorMessage = null;

        if (failedCount > 0) {
            String failureType = firstFailure == null
                    ? "UnknownException"
                    : firstFailure.getClass().getSimpleName();

            errorMessage = "ML scoring failed for "
                    + failedCount
                    + " of "
                    + attemptedCount
                    + " eligible transfer(s). First failure type: "
                    + failureType;

            log.warn(
                    "ML scoring failed for {} of {} eligible transfer(s)",
                    failedCount,
                    attemptedCount,
                    firstFailure);
        }

        return new AnomalyScoringResult(
                scores,
                attemptedCount,
                failedCount,
                errorMessage);
    }

    private List<LedgerEntryRecord> findCompletedDebits(
            List<LedgerEntryRecord> ledger) {

        return ledger.stream()
                .filter(entry -> DEBIT.equals(entry.entryType()))
                .filter(entry -> COMPLETED.equals(entry.status()))
                .sorted(Comparator.comparing(
                        LedgerEntryRecord::createdAt))
                .toList();
    }

    private Optional<AnomalyFeatures> buildFeatures(
            TransferRecord transfer,
            List<LedgerEntryRecord> matchingDebits,
            List<LedgerEntryRecord> allCompletedDebits) {

        if (!hasCompleteTimings(transfer) || matchingDebits.isEmpty()) {
            return Optional.empty();
        }

        LedgerEntryRecord debit = matchingDebits.get(0);

        long transactionDurationMs = millisBetween(
                transfer.startedAt(),
                transfer.completedAt());

        long debitProcessingTime = millisBetween(
                transfer.debitRequestedAt(),
                transfer.debitCompletedAt());

        long creditProcessingTime = millisBetween(
                transfer.creditRequestedAt(),
                transfer.creditCompletedAt());

        if (transactionDurationMs <= 0
                || debitProcessingTime < 0
                || creditProcessingTime < 0) {
            return Optional.empty();
        }

        Instant debitAt = debit.createdAt();

        int transactionsLast10min = countDebits(
                allCompletedDebits,
                debit.accountId(),
                debitAt.minus(Duration.ofMinutes(10)),
                debitAt);

        int transactionsLast1h = countDebits(
                allCompletedDebits,
                debit.accountId(),
                debitAt.minus(Duration.ofHours(1)),
                debitAt);

        if (transactionsLast10min < 1
                || transactionsLast1h < transactionsLast10min) {
            return Optional.empty();
        }

        return Optional.of(new AnomalyFeatures(
                transfer.amount(),
                transactionDurationMs,
                debitProcessingTime,
                creditProcessingTime,
                transactionsLast10min,
                transactionsLast1h));
    }

    private AnomalyTransferDetails toTransferDetails(
            TransferRecord transfer) {

        if (transfer.fromAccountId() == null
                || transfer.toAccountId() == null) {
            return null;
        }

        return new AnomalyTransferDetails(
                transfer.sourceBank(),
                transfer.destinationBank(),
                transfer.fromAccountId(),
                transfer.toAccountId(),
                transfer.amount(),
                transfer.currency(),
                transfer.status(),
                transfer.startedAt(),
                transfer.debitRequestedAt(),
                transfer.debitCompletedAt(),
                transfer.creditRequestedAt(),
                transfer.creditCompletedAt(),
                transfer.completedAt());
    }

    private boolean hasCompleteTimings(TransferRecord transfer) {
        return transfer.startedAt() != null
                && transfer.completedAt() != null
                && transfer.debitRequestedAt() != null
                && transfer.debitCompletedAt() != null
                && transfer.creditRequestedAt() != null
                && transfer.creditCompletedAt() != null;
    }

    private long millisBetween(Instant start, Instant end) {
        return Duration.between(start, end).toMillis();
    }

    private int countDebits(
            List<LedgerEntryRecord> entries,
            UUID accountId,
            Instant fromInclusive,
            Instant toInclusive) {

        return Math.toIntExact(entries.stream()
                .filter(entry -> accountId.equals(entry.accountId()))
                .filter(entry -> !entry.createdAt().isBefore(fromInclusive)
                        && !entry.createdAt().isAfter(toInclusive))
                .count());
    }
}

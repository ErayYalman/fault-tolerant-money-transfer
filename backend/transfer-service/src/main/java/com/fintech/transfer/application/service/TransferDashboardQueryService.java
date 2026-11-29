package com.fintech.transfer.application.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fintech.transfer.domain.model.TransferDailySummary;
import com.fintech.transfer.domain.port.in.GetTransferDashboardSummaryUseCase;
import com.fintech.transfer.domain.port.out.TransferRepository;

@Service
public class TransferDashboardQueryService
        implements GetTransferDashboardSummaryUseCase {

    private static final int MAX_RANGE_DAYS = 366;

    private static final ZoneId BUSINESS_ZONE =
            ZoneId.of("Europe/Istanbul");

    private final TransferRepository transferRepository;

    public TransferDashboardQueryService(
            TransferRepository transferRepository) {
        this.transferRepository = transferRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransferDailySummary> getDailySummary(
            String ownerSubject,
            LocalDate fromDate,
            LocalDate toDate) {

        if (ownerSubject == null || ownerSubject.isBlank()) {
            throw new IllegalArgumentException("ownerSubject must not be blank");
        }

        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException("fromDate and toDate must not be null");
        }

        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("fromDate must not be after toDate");
        }

        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(fromDate, toDate) + 1;
        if (daysBetween > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException(
                    "Date range must not exceed " + MAX_RANGE_DAYS + " days");
        }

        Instant fromInclusive = fromDate
                .atStartOfDay(BUSINESS_ZONE)
                .toInstant();

        Instant toExclusive = toDate
                .plusDays(1)
                .atStartOfDay(BUSINESS_ZONE)
                .toInstant();

        List<TransferDailySummary> persisted =
                transferRepository.findDailySummaryByOwnerSubject(
                        ownerSubject, fromInclusive, toExclusive);

        Map<LocalDate, TransferDailySummary> summaryByDate = new LinkedHashMap<>();
        for (TransferDailySummary item : persisted) {
            summaryByDate.put(item.transferDate(), item);
        }

        List<TransferDailySummary> result = new java.util.ArrayList<>();
        LocalDate current = fromDate;
        while (!current.isAfter(toDate)) {
            TransferDailySummary summary = summaryByDate.get(current);
            if (summary == null) {
                summary = TransferDailySummary.empty(current);
            }
            result.add(summary);
            current = current.plusDays(1);
        }

        return result;
    }
}

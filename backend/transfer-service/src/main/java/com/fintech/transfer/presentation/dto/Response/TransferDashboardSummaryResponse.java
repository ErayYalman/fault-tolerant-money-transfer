package com.fintech.transfer.presentation.dto.Response;

import java.time.LocalDate;
import java.util.List;

public record TransferDashboardSummaryResponse(
        LocalDate fromDate,
        LocalDate toDate,
        Totals totals,
        List<TransferDailySummaryResponse> daily) {

    public record Totals(
            long totalTransfers,
            long completedTransfers,
            long unsuccessfulTransfers,
            long inProgressTransfers) {
    }

    public static TransferDashboardSummaryResponse from(
            LocalDate fromDate,
            LocalDate toDate,
            List<TransferDailySummaryResponse> daily) {

        long totalTransfers = daily.stream()
                .mapToLong(TransferDailySummaryResponse::totalTransfers)
                .sum();

        long completedTransfers = daily.stream()
                .mapToLong(TransferDailySummaryResponse::completedTransfers)
                .sum();

        long unsuccessfulTransfers = daily.stream()
                .mapToLong(TransferDailySummaryResponse::unsuccessfulTransfers)
                .sum();

        long inProgressTransfers = daily.stream()
                .mapToLong(TransferDailySummaryResponse::inProgressTransfers)
                .sum();

        Totals totals = new Totals(
                totalTransfers,
                completedTransfers,
                unsuccessfulTransfers,
                inProgressTransfers);

        return new TransferDashboardSummaryResponse(
                fromDate,
                toDate,
                totals,
                List.copyOf(daily));
    }
}

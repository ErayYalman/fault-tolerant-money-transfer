package com.fintech.transfer.domain.model;

import java.time.LocalDate;

public record TransferDailySummary(
        LocalDate transferDate,
        long totalTransfers,
        long completedTransfers,
        long unsuccessfulTransfers,
        long inProgressTransfers) {

    public static TransferDailySummary empty(LocalDate date) {
        return new TransferDailySummary(
                date,
                0,
                0,
                0,
                0);
    }
}

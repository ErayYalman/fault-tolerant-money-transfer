package com.fintech.transfer.presentation.dto.Response;

import java.time.LocalDate;

public record TransferDailySummaryResponse(
        LocalDate transferDate,
        long totalTransfers,
        long completedTransfers,
        long unsuccessfulTransfers,
        long inProgressTransfers) {
}

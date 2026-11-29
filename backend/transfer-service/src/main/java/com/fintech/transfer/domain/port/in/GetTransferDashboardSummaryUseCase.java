package com.fintech.transfer.domain.port.in;

import java.time.LocalDate;
import java.util.List;

import com.fintech.transfer.domain.model.TransferDailySummary;

public interface GetTransferDashboardSummaryUseCase {

    List<TransferDailySummary> getDailySummary(
            String ownerSubject,
            LocalDate fromDate,
            LocalDate toDate);
}

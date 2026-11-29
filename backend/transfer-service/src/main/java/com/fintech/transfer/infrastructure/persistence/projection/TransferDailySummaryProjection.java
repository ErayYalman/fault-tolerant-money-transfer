package com.fintech.transfer.infrastructure.persistence.projection;

import java.time.LocalDate;

public interface TransferDailySummaryProjection {

    LocalDate getTransferDate();

    Long getTotalTransfers();

    Long getCompletedTransfers();

    Long getUnsuccessfulTransfers();

    Long getInProgressTransfers();
}

package com.fintech.payment.b.application.service;

import com.fintech.payment.b.domain.model.InternalTransfer;

public record InternalTransferResult(
        InternalTransfer transfer,
        boolean replayed
) {
}

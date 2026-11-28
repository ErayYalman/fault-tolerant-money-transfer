package com.fintech.payment.b.presentation.dto;

public record InternalTransferErrorResponse(
        int status,
        String title,
        String detail
) {
}

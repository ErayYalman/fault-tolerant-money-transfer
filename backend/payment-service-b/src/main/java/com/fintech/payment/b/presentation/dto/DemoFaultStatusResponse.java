package com.fintech.payment.b.presentation.dto;

public record DemoFaultStatusResponse(
        boolean enabled,
        boolean bankBCreditFailureArmed
) {
}

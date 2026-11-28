package com.fintech.payment.b.application.exception;

public final class CompensationInvariantViolationException
        extends RuntimeException {

    public CompensationInvariantViolationException(String message) {
        super(message);
    }
}

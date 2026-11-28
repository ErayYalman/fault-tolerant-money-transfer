package com.fintech.transfer.application.exception;

public class RecipientLookupUnavailableException extends RuntimeException {

    public RecipientLookupUnavailableException() {
        super("Recipient lookup service returned an empty response");
    }

    public RecipientLookupUnavailableException(Throwable cause) {
        super("Recipient lookup service failed", cause);
    }
}

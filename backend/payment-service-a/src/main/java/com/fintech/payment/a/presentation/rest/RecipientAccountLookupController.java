package com.fintech.payment.a.presentation.rest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fintech.payment.a.application.service.RecipientAccountQueryService;
import com.fintech.payment.a.presentation.dto.RecipientAccountLookupResponse;

@RestController
@RequestMapping("/internal/recipient-accounts")
public class RecipientAccountLookupController {

    private final RecipientAccountQueryService queryService;

    public RecipientAccountLookupController(
            RecipientAccountQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/{accountNumber}")
    public ResponseEntity<RecipientAccountLookupResponse> findByAccountNumber(
            @PathVariable String accountNumber) {

        try {
            return queryService.findByAccountNumber(accountNumber)
                    .map(account -> ResponseEntity.ok(
                            RecipientAccountLookupResponse.from(account)))
                    .orElseGet(() -> ResponseEntity.notFound().build());

        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    exception.getMessage(),
                    exception);
        }
    }
}

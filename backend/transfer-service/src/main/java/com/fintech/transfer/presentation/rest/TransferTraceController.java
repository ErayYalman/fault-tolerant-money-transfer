package com.fintech.transfer.presentation.rest;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fintech.transfer.application.service.TransferTraceQueryService;
import com.fintech.transfer.presentation.dto.Response.TransferTraceResponse;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/v1/platform/transfers")
public class TransferTraceController {

    private final TransferTraceQueryService queryService;

    public TransferTraceController(
            TransferTraceQueryService queryService) {
        this.queryService = queryService;
    }

    @Operation(
            summary = "Get read-only transfer Saga trace",
            description = """
                    Returns the transfer lifecycle timestamps,
                    current Saga state and Transfer Service Outbox
                    event metadata. Does not expose event payloads.
                    """)
    @GetMapping("/{transferId}/trace")
    public ResponseEntity<TransferTraceResponse> getTrace(
            @PathVariable UUID transferId) {

        return ResponseEntity.ok(
                TransferTraceResponse.from(
                        queryService.getTrace(transferId)));
    }
}

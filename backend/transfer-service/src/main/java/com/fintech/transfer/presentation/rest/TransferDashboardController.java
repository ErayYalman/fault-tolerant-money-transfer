package com.fintech.transfer.presentation.rest;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fintech.transfer.application.service.TransferDashboardQueryService;
import com.fintech.transfer.domain.model.TransferDailySummary;
import com.fintech.transfer.presentation.dto.Response.TransferDashboardSummaryResponse;
import com.fintech.transfer.presentation.dto.Response.TransferDailySummaryResponse;
import com.fintech.transfer.presentation.mapper.TransferDashboardMapper;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1/transfers")
@Tag(name = "Transfers", description = "Transfer lifecycle management endpoints")
public class TransferDashboardController {

    private final TransferDashboardQueryService dashboardQueryService;
    private final TransferDashboardMapper mapper;

    public TransferDashboardController(
            TransferDashboardQueryService dashboardQueryService,
            TransferDashboardMapper mapper) {
        this.dashboardQueryService = dashboardQueryService;
        this.mapper = mapper;
    }

    @Operation(summary = "Get transfer dashboard summary", description = """
            Returns daily transfer summary for the authenticated customer
            within the requested business date range. Results are isolated
            by the JWT subject claim.
            """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Dashboard summary returned"),
        @ApiResponse(responseCode = "400", description = "Invalid date range"),
        @ApiResponse(responseCode = "401", description = "Authentication required"),
        @ApiResponse(responseCode = "403", description = "CUSTOMER role required")
    })
    @GetMapping("/dashboard/summary")
    public ResponseEntity<TransferDashboardSummaryResponse> getDashboardSummary(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "Start date (inclusive), format yyyy-MM-dd", required = true)
            @NotNull @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,

            @Parameter(description = "End date (inclusive), format yyyy-MM-dd", required = true)
            @NotNull @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {

        String ownerSubject = jwt.getSubject();

        List<TransferDailySummary> summaries = dashboardQueryService.getDailySummary(
                ownerSubject, fromDate, toDate);

        List<TransferDailySummaryResponse> dailyResponses = summaries.stream()
                .map(mapper::toResponse)
                .toList();

        TransferDashboardSummaryResponse response =
                TransferDashboardSummaryResponse.from(fromDate, toDate, dailyResponses);

        return ResponseEntity.ok(response);
    }
}

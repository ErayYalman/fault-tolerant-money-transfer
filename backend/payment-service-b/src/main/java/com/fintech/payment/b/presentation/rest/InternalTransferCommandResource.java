package com.fintech.payment.b.presentation.rest;

import com.fintech.payment.b.application.exception.IdempotencyConflictException;
import com.fintech.payment.b.application.exception.InternalTransferAccountNotFoundException;
import com.fintech.payment.b.application.service.InternalTransferApplicationService;
import com.fintech.payment.b.application.service.InternalTransferCommand;
import com.fintech.payment.b.application.service.InternalTransferResult;
import com.fintech.payment.b.domain.exception.AccountNotActiveException;
import com.fintech.payment.b.domain.exception.CurrencyMismatchException;
import com.fintech.payment.b.domain.exception.InsufficientFundsException;
import com.fintech.payment.b.presentation.dto.CreateInternalTransferRequest;
import com.fintech.payment.b.presentation.dto.InternalTransferErrorResponse;
import com.fintech.payment.b.presentation.dto.InternalTransferResponse;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import io.quarkus.security.identity.SecurityIdentity;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/v1/bank-b/accounts/internal-transfers")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Tag(
        name = "Bank B Internal Transfers",
        description = "Transfers between customer-owned Bank B accounts"
)
public class InternalTransferCommandResource {

    private final InternalTransferApplicationService applicationService;
    private final SecurityIdentity securityIdentity;

    @Inject
    public InternalTransferCommandResource(
            InternalTransferApplicationService applicationService,
            SecurityIdentity securityIdentity
    ) {
        this.applicationService = applicationService;
        this.securityIdentity = securityIdentity;
    }

    @POST
    @RolesAllowed("CUSTOMER")
    @Operation(
            summary = "Transfer money between own Bank B accounts",
            description = """
                    Transfers money atomically between two active Bank B accounts
                    owned by the authenticated customer.

                    Both accounts must use the same currency.
                    Repeated requests with the same idempotency key and content
                    return the previously completed transfer.
                    """
    )
    @APIResponse(
            responseCode = "201",
            description = "Internal transfer completed"
    )
    @APIResponse(
            responseCode = "200",
            description = "Previously completed transfer returned"
    )
    @APIResponse(
            responseCode = "400",
            description = "Invalid request"
    )
    @APIResponse(
            responseCode = "401",
            description = "Authentication required"
    )
    @APIResponse(
            responseCode = "403",
            description = "CUSTOMER role required"
    )
    @APIResponse(
            responseCode = "404",
            description = "Account not found or not owned by customer"
    )
    @APIResponse(
            responseCode = "409",
            description = "Idempotency key reused with different content"
    )
    @APIResponse(
            responseCode = "422",
            description = "Inactive account, insufficient funds or currency mismatch"
    )
    public Response createInternalTransfer(
            CreateInternalTransferRequest request
    ) {
        try {
            if (request == null) {
                throw new IllegalArgumentException("Request body is required");
            }

            InternalTransferCommand command = request.toCommand();

            String ownerSubject = securityIdentity.getPrincipal().getName();

            InternalTransferResult result = applicationService.execute(
                    ownerSubject,
                    command
            );

            InternalTransferResponse response =
                    InternalTransferResponse.from(
                            result.transfer(),
                            result.replayed()
                    );

            return Response
                    .status(result.replayed()
                            ? Response.Status.OK
                            : Response.Status.CREATED)
                    .entity(response)
                    .build();

        } catch (InternalTransferAccountNotFoundException exception) {
            return error(
                    404,
                    "Not Found",
                    exception.getMessage()
            );

        } catch (IdempotencyConflictException exception) {
            return error(
                    409,
                    "Conflict",
                    exception.getMessage()
            );

        } catch (AccountNotActiveException
                 | CurrencyMismatchException
                 | InsufficientFundsException exception) {
            return error(
                    422,
                    "Unprocessable Entity",
                    exception.getMessage()
            );

        } catch (IllegalArgumentException exception) {
            return error(
                    400,
                    "Bad Request",
                    exception.getMessage()
            );
        }
    }

    private Response error(
            int status,
            String title,
            String detail
    ) {
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .entity(new InternalTransferErrorResponse(
                        status,
                        title,
                        detail
                ))
                .build();
    }
}

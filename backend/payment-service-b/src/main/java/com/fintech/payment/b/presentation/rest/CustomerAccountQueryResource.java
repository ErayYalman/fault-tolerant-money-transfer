package com.fintech.payment.b.presentation.rest;

import java.util.UUID;

import com.fintech.payment.b.application.service.CustomerAccountLedgerQueryService;
import com.fintech.payment.b.application.service.CustomerAccountQueryService;
import com.fintech.payment.b.presentation.dto.AccountPageResponse;
import com.fintech.payment.b.presentation.dto.LedgerEntryPageResponse;

import io.quarkus.security.identity.SecurityIdentity;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/v1/bank-b/accounts")
@Produces(MediaType.APPLICATION_JSON)
@Tag(
        name = "Bank B Customer Accounts",
        description = "Customer-owned Bank B accounts and account ledger"
)
public class CustomerAccountQueryResource {

    private final CustomerAccountQueryService accountQueryService;
    private final CustomerAccountLedgerQueryService ledgerQueryService;
    private final SecurityIdentity securityIdentity;

    @Inject
    public CustomerAccountQueryResource(
            CustomerAccountQueryService accountQueryService,
            CustomerAccountLedgerQueryService ledgerQueryService,
            SecurityIdentity securityIdentity
    ) {
        this.accountQueryService = accountQueryService;
        this.ledgerQueryService = ledgerQueryService;
        this.securityIdentity = securityIdentity;
    }

    @GET
    @RolesAllowed("CUSTOMER")
    @Operation(
            summary = "List own Bank B accounts",
            description = """
                    Returns paginated Bank B accounts owned by the
                    authenticated customer. Ownership is derived from
                    the authenticated identity.
                    """
    )
    public AccountPageResponse findOwnAccounts(
            @QueryParam("page")
            @DefaultValue("0") int page,

            @QueryParam("size")
            @DefaultValue("20") int size
    ) {
        try {
            return AccountPageResponse.from(
                    accountQueryService.findOwnedAccounts(
                            authenticatedSubject(),
                            page,
                            size
                    )
            );
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(exception.getMessage());
        }
    }

    @GET
    @Path("/{accountId}/ledger")
    @RolesAllowed("CUSTOMER")
    @Operation(
            summary = "Get own Bank B account ledger",
            description = """
                    Returns a paginated ledger for an account owned by
                    the authenticated customer. Unknown and non-owned
                    accounts both return 404.
                    Entries are ordered from newest to oldest.
                    """
    )
    public LedgerEntryPageResponse findOwnAccountLedger(
            @PathParam("accountId") String accountId,

            @QueryParam("page")
            @DefaultValue("0") int page,

            @QueryParam("size")
            @DefaultValue("20") int size
    ) {
        try {
            UUID parsedAccountId = UUID.fromString(accountId);

            return ledgerQueryService.findOwnedAccountLedger(
                    authenticatedSubject(),
                    parsedAccountId,
                    page,
                    size
            )
                    .map(LedgerEntryPageResponse::from)
                    .orElseThrow(NotFoundException::new);

        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(
                    "accountId must be a valid UUID, and pagination parameters must be valid");
        }
    }

    private String authenticatedSubject() {
        return securityIdentity.getPrincipal().getName();
    }
}

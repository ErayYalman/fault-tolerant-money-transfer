package com.fintech.payment.b.presentation.rest;

import com.fintech.payment.b.application.service.DemoCreditFailureSwitch;
import com.fintech.payment.b.presentation.dto.DemoFaultStatusResponse;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/v1/platform/demo/faults")
@Produces(MediaType.APPLICATION_JSON)
public class PlatformDemoFaultResource {

    private final DemoCreditFailureSwitch demoCreditFailureSwitch;

    @Inject
    public PlatformDemoFaultResource(
            DemoCreditFailureSwitch demoCreditFailureSwitch
    ) {
        this.demoCreditFailureSwitch = demoCreditFailureSwitch;
    }

    @GET
    @RolesAllowed("ADMIN")
    public DemoFaultStatusResponse getStatus() {
        return new DemoFaultStatusResponse(
                demoCreditFailureSwitch.isEnabled(),
                demoCreditFailureSwitch.isCreditFailureArmed()
        );
    }

    @POST
    @Path("/bank-b-credit-failure")
    @RolesAllowed("ADMIN")
    public DemoFaultStatusResponse armBankBCreditFailure() {
        ensureEnabled();

        demoCreditFailureSwitch.armCreditFailure();

        return getStatus();
    }

    @POST
    @Path("/bank-b-credit-failure/disarm")
    @RolesAllowed("ADMIN")
    public DemoFaultStatusResponse disarmBankBCreditFailure() {
        ensureEnabled();

        demoCreditFailureSwitch.disarmCreditFailure();

        return getStatus();
    }

    private void ensureEnabled() {
        if (!demoCreditFailureSwitch.isEnabled()) {
            throw new NotFoundException(
                    "Demo fault injection is disabled"
            );
        }
    }
}

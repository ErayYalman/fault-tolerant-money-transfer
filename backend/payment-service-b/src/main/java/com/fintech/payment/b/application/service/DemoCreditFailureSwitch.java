package com.fintech.payment.b.application.service;

import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class DemoCreditFailureSwitch {

    @ConfigProperty(
            name = "app.demo.faults.enabled",
            defaultValue = "false"
    )
    boolean enabled;

    private final AtomicBoolean creditFailureArmed =
            new AtomicBoolean(false);

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isCreditFailureArmed() {
        return enabled && creditFailureArmed.get();
    }

    public void armCreditFailure() {
        if (!enabled) {
            throw new IllegalStateException(
                    "Demo fault injection is disabled"
            );
        }

        creditFailureArmed.set(true);
    }

    public void disarmCreditFailure() {
        creditFailureArmed.set(false);
    }

    public boolean consumeCreditFailure() {
        return enabled
                && creditFailureArmed.compareAndSet(true, false);
    }
}

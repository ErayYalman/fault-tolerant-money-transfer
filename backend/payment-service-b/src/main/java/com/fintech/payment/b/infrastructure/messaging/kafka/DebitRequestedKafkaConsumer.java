package com.fintech.payment.b.infrastructure.messaging.kafka;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.payment.b.application.messaging.command.DebitRequestedCommand;
import com.fintech.payment.b.application.service.DebitCommandHandlingService;

import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class DebitRequestedKafkaConsumer {

    private static final Logger LOG =
            Logger.getLogger(DebitRequestedKafkaConsumer.class);

    private final ObjectMapper objectMapper;
    private final DebitCommandHandlingService handlingService;

    public DebitRequestedKafkaConsumer(
            ObjectMapper objectMapper,
            DebitCommandHandlingService handlingService) {
        this.objectMapper = objectMapper;
        this.handlingService = handlingService;
    }

    @Incoming("debit-requested")
    @Blocking
    public void onDebitRequested(String payload) {

        final DebitRequestedCommand command;

        try {
            command = objectMapper.readValue(
                    payload,
                    DebitRequestedCommand.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException(
                    "Invalid debit-requested command payload",
                    exception);
        }

        DebitCommandHandlingService.Result result =
                handlingService.handle(command);

        switch (result) {
            case PROCESSED -> LOG.infof(
                    "Debit command processed for correlationId %s",
                    command.correlationId());

            case BUSINESS_FAILURE -> LOG.infof(
                    "Debit command rejected for correlationId %s",
                    command.correlationId());

            case DUPLICATE -> LOG.infof(
                    "Ignoring duplicate debit command for correlationId %s",
                    command.correlationId());
        }
    }
}

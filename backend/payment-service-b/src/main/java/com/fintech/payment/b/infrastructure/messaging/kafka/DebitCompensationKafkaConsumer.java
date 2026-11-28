package com.fintech.payment.b.infrastructure.messaging.kafka;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.payment.b.application.messaging.command.DebitCompensationCommand;
import com.fintech.payment.b.application.service.DebitCompensationHandlingService;

import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class DebitCompensationKafkaConsumer {

    private static final Logger LOG =
            Logger.getLogger(DebitCompensationKafkaConsumer.class);

    private final ObjectMapper objectMapper;
    private final DebitCompensationHandlingService handlingService;

    public DebitCompensationKafkaConsumer(
            ObjectMapper objectMapper,
            DebitCompensationHandlingService handlingService
    ) {
        this.objectMapper = objectMapper;
        this.handlingService = handlingService;
    }

    @Incoming("debit-compensate")
    @Blocking
    public void onDebitCompensate(String payload) {
        final DebitCompensationCommand command;

        try {
            command = objectMapper.readValue(
                    payload,
                    DebitCompensationCommand.class
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException(
                    "Invalid debit-compensate command payload",
                    exception
            );
        }

        DebitCompensationHandlingService.Result result =
                handlingService.handle(command);

        switch (result) {
            case PROCESSED -> LOG.infof(
                    "Debit compensation processed for correlationId %s",
                    command.correlationId()
            );

            case DUPLICATE -> LOG.infof(
                    "Ignoring duplicate debit compensation for correlationId %s",
                    command.correlationId()
            );
        }
    }
}

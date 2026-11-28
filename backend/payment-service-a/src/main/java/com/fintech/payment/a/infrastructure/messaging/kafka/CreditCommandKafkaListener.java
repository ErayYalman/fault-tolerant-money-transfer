package com.fintech.payment.a.infrastructure.messaging.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.payment.a.application.messaging.command.CreditRequestedCommand;
import com.fintech.payment.a.application.service.CreditCommandHandlingService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "app.kafka.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class CreditCommandKafkaListener {

    private static final Logger log =
            LoggerFactory.getLogger(CreditCommandKafkaListener.class);

    private final ObjectMapper objectMapper;
    private final CreditCommandHandlingService handlingService;

    public CreditCommandKafkaListener(
            ObjectMapper objectMapper,
            CreditCommandHandlingService handlingService
    ) {
        this.objectMapper = objectMapper;
        this.handlingService = handlingService;
    }

    @KafkaListener(
            topics = PaymentKafkaTopics.BANK_A_CREDIT_REQUESTED
    )
    public void onCreditRequested(String payload) {

        final CreditRequestedCommand command;

        try {
            command = objectMapper.readValue(
                    payload,
                    CreditRequestedCommand.class
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException(
                    "Invalid credit-requested command payload",
                    exception
            );
        }

        CreditCommandHandlingService.Result result =
                handlingService.handle(command);

        switch (result) {
            case PROCESSED -> log.info(
                    "Credit command processed for correlationId {}",
                    command.correlationId()
            );

            case BUSINESS_FAILURE -> log.info(
                    "Credit command rejected for correlationId {}",
                    command.correlationId()
            );

            case DUPLICATE -> log.info(
                    "Ignoring duplicate credit command for correlationId {}",
                    command.correlationId()
            );
        }
    }
}

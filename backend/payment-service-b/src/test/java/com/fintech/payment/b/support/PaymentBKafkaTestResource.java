package com.fintech.payment.b.support;

import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.utility.DockerImageName;

import com.fintech.payment.b.infrastructure.messaging.kafka.PaymentBKafkaTopics;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

public class PaymentBKafkaTestResource
        implements QuarkusTestResourceLifecycleManager {

    private final ConfluentKafkaContainer kafka = new ConfluentKafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.8.1"));

    private static volatile ConfluentKafkaContainer activeKafka;

    @Override
    public Map<String, String> start() {
        kafka.start();

        try {
            createTopics();
        } catch (Exception exception) {
            kafka.stop();

            throw new IllegalStateException(
                    "Could not create Bank B Kafka test topics",
                    exception);
        }

        activeKafka = kafka;

        String bootstrapServers = kafka.getBootstrapServers();

        return Map.ofEntries(
                // Hem genel Kafka hem de SmallRye Kafka için bootstrap adresi
                Map.entry("kafka.bootstrap.servers", bootstrapServers),

                Map.entry(
                        "mp.messaging.connector.smallrye-kafka.bootstrap.servers",
                        bootstrapServers),

                // Her test çalışmasında benzersiz group.id ile stale offset çakışmalarını önle
                Map.entry(
                        "mp.messaging.incoming.credit-requested.group.id",
                        "payment-service-b-e2e-" + UUID.randomUUID()),

                // Mesajın kaçırılmaması için en baştan okumayı garantile
                Map.entry(
                        "mp.messaging.incoming.credit-requested.auto.offset.reset",
                        "earliest"),

                // Bank B debit consumer — benzersiz group.id
                Map.entry(
                        "mp.messaging.incoming.debit-requested.enabled",
                        "true"),

                Map.entry(
                        "mp.messaging.incoming.debit-requested.group.id",
                        "payment-service-b-debit-e2e-" + UUID.randomUUID()),

                Map.entry(
                        "mp.messaging.incoming.debit-requested.auto.offset.reset",
                        "earliest"),

                // Bank B debit compensation consumer — benzersiz group.id
                Map.entry(
                        "mp.messaging.incoming.debit-compensate.enabled",
                        "true"),

                Map.entry(
                        "mp.messaging.incoming.debit-compensate.group.id",
                        "payment-service-b-debit-compensation-e2e-"
                                + UUID.randomUUID()),

                Map.entry(
                        "mp.messaging.incoming.debit-compensate.auto.offset.reset",
                        "earliest"),

                Map.entry("app.outbox.send-timeout-ms", "1000"),

                // Outgoing payment-events channel — etkinleştirilerek
                // debit-completed / debit-compensated event'leri
                // gerçek Kafka broker'ına yayımlanabilir.
                Map.entry(
                        "mp.messaging.outgoing.payment-events.enabled",
                        "true"));
    }

    private void createTopics() throws Exception {
        Properties properties = new Properties();
        properties.put(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafka.getBootstrapServers());

        try (AdminClient admin = AdminClient.create(properties)) {
            admin.createTopics(List.of(
                            new NewTopic(
                                    PaymentBKafkaTopics.CREDIT_REQUESTED,
                                    1,
                                    (short) 1),
                            new NewTopic(
                                    PaymentBKafkaTopics.CREDIT_COMPLETED,
                                    1,
                                    (short) 1),
                            new NewTopic(
                                    PaymentBKafkaTopics.CREDIT_FAILED,
                                    1,
                                    (short) 1),
                            new NewTopic(
                                    PaymentBKafkaTopics.BANK_B_DEBIT_REQUESTED,
                                    1,
                                    (short) 1),
                            new NewTopic(
                                    PaymentBKafkaTopics.DEBIT_COMPLETED,
                                    1,
                                    (short) 1),
                            new NewTopic(
                                    PaymentBKafkaTopics.DEBIT_FAILED,
                                    1,
                                    (short) 1),
                            new NewTopic(
                                    PaymentBKafkaTopics.BANK_B_DEBIT_COMPENSATE,
                                    1,
                                    (short) 1),
                            new NewTopic(
                                    PaymentBKafkaTopics.DEBIT_COMPENSATED,
                                    1,
                                    (short) 1)))
                    .all().get(30, TimeUnit.SECONDS);
        }
    }

    @Override
    public void stop() {
        try {
            kafka.stop();
        } finally {
            if (activeKafka == kafka) {
                activeKafka = null;
            }
        }
    }

    public static void pauseBroker() {
        ConfluentKafkaContainer container = requireActiveKafka();

        container.getDockerClient()
                .pauseContainerCmd(container.getContainerId())
                .exec();
    }

    public static void resumeBroker() {
        ConfluentKafkaContainer container = requireActiveKafka();

        container.getDockerClient()
                .unpauseContainerCmd(container.getContainerId())
                .exec();
    }

    private static ConfluentKafkaContainer requireActiveKafka() {
        ConfluentKafkaContainer container = activeKafka;

        if (container == null || !container.isRunning()) {
            throw new IllegalStateException(
                    "Kafka test container is not running");
        }

        return container;
    }
}
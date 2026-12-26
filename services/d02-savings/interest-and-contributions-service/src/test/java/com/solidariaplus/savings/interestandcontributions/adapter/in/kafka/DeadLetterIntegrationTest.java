package com.solidariaplus.savings.interestandcontributions.adapter.in.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.solidariaplus.savings.interestandcontributions.adapter.in.InboundAdapterTest;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;

@Tag("integration")
@SpringBootTest(
        properties = {
            InboundAdapterTest.INBOUND,
            "spring.grpc.server.port=0",
            "solidaria.contributions.kafka.retry-intervals-ms=100,100"
        })
class DeadLetterIntegrationTest extends InboundAdapterTest {

    private static final String TOPIC = "teller-transactions.events";
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    static {
        KAFKA.start();
    }

    @DynamicPropertySource
    static void kafka(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired
    private KafkaTemplate<Object, Object> template;

    private static String payment() {
        UUID id = UUID.randomUUID();
        return """
                {"specversion":"1.0","id":"%s","source":"test","type":"%s","data":{"paymentId":"%s",
                "transactionId":"%s","memberId":"%s","amountCents":1,"occurredAt":"2027-01-15T12:00:00Z"}}
                """.formatted(id, TellerEventsKafkaConsumer.RECEIVED, id, id, id);
    }

    @Test
    void deadLettersAnInvalidEventAtOnceAndAnUnknownMemberAfterItsRetries() {
        doThrow(new DomainException(DomainException.Code.MEMBER_NOT_FOUND, "unknown"))
                .when(receivePayment)
                .receive(any());

        template.send(TOPIC, "a", "not json");
        template.send(TOPIC, "a", payment());

        verify(receivePayment, timeout(30_000).times(3)).receive(any());
        assertThat(deadLetters(2)).first().isEqualTo("not json");
    }

    private static List<String> deadLetters(int expected) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dead-letter-check",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<String> values = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer =
                new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC + ".interest-and-contributions.dlt"));
            long deadline = System.currentTimeMillis() + 30_000;
            while (values.size() < expected && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> values.add(record.value()));
            }
        }
        assertThat(values).hasSize(expected);
        return values;
    }
}

package com.solidariaplus.membership.membermanagement.infrastructure.messaging.publisher;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.solidariaplus.membership.membermanagement.domain.event.*;
import com.solidariaplus.membership.membermanagement.domain.port.out.KafkaEventPublisher;
import java.time.Instant;
import java.util.UUID;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaEventPublisherImpl implements KafkaEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public KafkaEventPublisherImpl(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void publish(MemberRegistered event) {
        sendEvent("member-management.events", event.getMemberId().toString(), event);
    }

    @Override
    public void publish(MemberAdmitted event) {
        sendEvent("member-management.events", event.getMemberId().toString(), event);
    }

    @Override
    public void publish(MemberSuspended event) {
        sendEvent("member-management.events", event.getMemberId().toString(), event);
    }

    @Override
    public void publish(MembershipEnded event) {
        sendEvent("member-management.events", event.getMemberId().toString(), event);
    }

    @Override
    public void publish(EligibilityChanged event) {
        sendEvent("member-management.events", event.getMemberId().toString(), event);
    }

    @Override
    public void publish(EligibilityHeartbeat event) {
        sendEvent("member-management.events", "heartbeat", event);
    }

    @Override
    public void publish(ScreeningMatchFound event) {
        sendEvent("member-management.screening", event.getMemberId().toString(), event);
    }

    private void sendEvent(String topic, String key, Object event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            CloudEventWrapper wrapper = new CloudEventWrapper(
                    UUID.randomUUID().toString(),
                    "/services/member-management-service",
                    event.getClass().getSimpleName().replace("Impl", "") + ".v1",
                    key,
                    Instant.now().toString(),
                    "application/json",
                    "urn:solidariaplus:schema:membership:"
                            + event.getClass().getSimpleName().replace("Impl", "") + ":v1",
                    UUID.randomUUID().toString(),
                    payload);
            String json = objectMapper.writeValueAsString(wrapper);
            kafkaTemplate.send(topic, key, json);
        } catch (Exception e) {
            throw new RuntimeException("Failed to publish event to Kafka", e);
        }
    }

    // CloudEvents wrapper
    public record CloudEventWrapper(
            String id,
            String source,
            String type,
            String subject,
            String time,
            String datacontenttype,
            String dataschema,
            String correlationid,
            String data) {}
}

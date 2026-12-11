package com.solidariaplus.membership.smartkyconboarding.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.application.command.ProcessUploadedDocumentCommand;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ProcessUploadedDocumentUseCase;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

class KycDocumentUploadedListenerTest {
    private static final String VALID_EVENT = """
            {
              "specversion":"1.0",
              "id":"0193a1e0-0c01-7b2c-8d3e-4f5a6b7c8d21",
              "source":"/services/smart-kyc-onboarding-service",
              "type":"ec.solidariaplus.membership.KycDocumentUploaded.v1",
              "subject":"0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90",
              "time":"2026-11-25T15:10:00Z",
              "datacontenttype":"application/json",
              "dataschema":"urn:solidariaplus:schema:membership:KycDocumentUploaded:v1",
              "correlationid":"0193a1b2-4c5d-7e6f-8a9b-0c1d2e3f4a74",
              "data":{
                "jobId":"0193a1e0-0c01-7b2c-8d3e-4f5a6b7c8d21",
                "kycFileId":"0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90",
                "documentId":"0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e72",
                "documentType":"IDENTITY_CARD_FRONT",
                "objectKey":"files/0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90/0192e7d1-5a6b-7c8d-9e0f-1a2b3c4d5e72",
                "uploadedAt":"2026-11-25T15:10:00Z"
              }
            }
            """;

    @Test
    void validatesCloudEventAndCallsProcessingPort() {
        ProcessUploadedDocumentUseCase useCase = mock(ProcessUploadedDocumentUseCase.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        KycDocumentUploadedListener listener =
                new KycDocumentUploadedListener(JsonMapper.builder().build(), useCase, rabbitTemplate);
        Message message = message(VALID_EVENT);

        listener.onKycDocumentUploaded(message);

        verify(useCase).process(org.mockito.ArgumentMatchers.any(ProcessUploadedDocumentCommand.class));
        verify(rabbitTemplate, never())
                .send(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any(Message.class));
    }

    @Test
    void invalidCloudEventIsSentToConfiguredDeadLetterExchange() {
        ProcessUploadedDocumentUseCase useCase = mock(ProcessUploadedDocumentUseCase.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        KycDocumentUploadedListener listener =
                new KycDocumentUploadedListener(JsonMapper.builder().build(), useCase, rabbitTemplate);
        Message message = message(VALID_EVENT.replace("\"specversion\":\"1.0\"", "\"specversion\":\"2.0\""));

        listener.onKycDocumentUploaded(message);

        verify(useCase, never()).process(org.mockito.ArgumentMatchers.any());
        verify(rabbitTemplate)
                .send(
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.DLX_EXCHANGE),
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.ROUTING_KEY),
                        same(message));
        assertThat(message.getMessageProperties().getHeaders()).containsEntry("x-ms02-failure", "invalid-contract");
    }

    @Test
    void mismatchedSubjectIsSentToConfiguredDeadLetterExchange() {
        ProcessUploadedDocumentUseCase useCase = mock(ProcessUploadedDocumentUseCase.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        KycDocumentUploadedListener listener =
                new KycDocumentUploadedListener(JsonMapper.builder().build(), useCase, rabbitTemplate);
        Message message = message(VALID_EVENT.replace(
                "\"subject\":\"0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90\"",
                "\"subject\":\"0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91\""));

        listener.onKycDocumentUploaded(message);

        verify(useCase, never()).process(org.mockito.ArgumentMatchers.any());
        verify(rabbitTemplate)
                .send(
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.DLX_EXCHANGE),
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.ROUTING_KEY),
                        same(message));
    }

    @Test
    void transientFailuresUseWaitQueueAndStopAfterFiveRetries() {
        ProcessUploadedDocumentUseCase useCase = mock(ProcessUploadedDocumentUseCase.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        when(useCase.process(org.mockito.ArgumentMatchers.any())).thenThrow(new IllegalStateException());
        KycDocumentUploadedListener listener =
                new KycDocumentUploadedListener(JsonMapper.builder().build(), useCase, rabbitTemplate);
        Message retry = message(VALID_EVENT);

        listener.onKycDocumentUploaded(retry);

        verify(rabbitTemplate)
                .send(
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.WAIT_EXCHANGE),
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.ROUTING_KEY),
                        same(retry));
        assertThat(retry.getMessageProperties().getExpiration()).isEqualTo("1000");
        assertThat(retry.getMessageProperties().getHeaders())
                .containsEntry(KycDocumentUploadedListener.RETRY_HEADER, 1);

        Message exhausted = message(VALID_EVENT);
        exhausted.getMessageProperties().setHeader(KycDocumentUploadedListener.RETRY_HEADER, 5);
        listener.onKycDocumentUploaded(exhausted);
        verify(rabbitTemplate)
                .send(
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.DLX_EXCHANGE),
                        org.mockito.ArgumentMatchers.eq(KycDocumentUploadedListener.ROUTING_KEY),
                        same(exhausted));
        assertThat(exhausted.getMessageProperties().getHeaders()).containsEntry("x-ms02-failure", "retry-limit");
    }

    private static Message message(String payload) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType("application/cloudevents+json");
        return new Message(payload.getBytes(StandardCharsets.UTF_8), properties);
    }
}

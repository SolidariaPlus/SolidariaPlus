package com.solidariaplus.membership.smartkyconboarding.infrastructure.messaging;

import com.solidariaplus.membership.smartkyconboarding.application.command.ProcessUploadedDocumentCommand;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.ProcessUploadedDocumentUseCase;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import java.time.Instant;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consumes validated KycDocumentUploaded CloudEvents and routes transient failures through the wait queue. */
@Component
@ConditionalOnProperty(name = "app.messaging.rabbit-enabled", havingValue = "true")
public final class KycDocumentUploadedListener {
    static final String QUEUE = "smart-kyc-onboarding.processing";
    static final String WAIT_EXCHANGE = "solidaria.wait";
    static final String DLX_EXCHANGE = "solidaria.dlx";
    static final String ROUTING_KEY = "smart-kyc-onboarding.processing";
    static final String RETRY_HEADER = "x-ms02-retry-count";
    static final int MAX_RETRIES = 5;
    private static final String EVENT_TYPE = "ec.solidariaplus.membership.KycDocumentUploaded.v1";
    private static final String DATA_SCHEMA = "urn:solidariaplus:schema:membership:KycDocumentUploaded:v1";
    private static final String CONTENT_TYPE = "application/cloudevents+json";

    private final JsonMapper mapper;
    private final ProcessUploadedDocumentUseCase processUploadedDocument;
    private final RabbitTemplate rabbitTemplate;

    public KycDocumentUploadedListener(
            JsonMapper mapper, ProcessUploadedDocumentUseCase processUploadedDocument, RabbitTemplate rabbitTemplate) {
        this.mapper = mapper;
        this.processUploadedDocument = processUploadedDocument;
        this.rabbitTemplate = rabbitTemplate;
    }

    @RabbitListener(queues = QUEUE)
    public void onKycDocumentUploaded(Message message) {
        try {
            processUploadedDocument.process(parse(message));
        } catch (InvalidCloudEventException invalidEvent) {
            routeToDeadLetter(message, "invalid-contract");
        } catch (RuntimeException processingFailure) {
            routeForRetryOrDeadLetter(message);
        }
    }

    ProcessUploadedDocumentCommand parse(Message message) {
        try {
            if (!CONTENT_TYPE.equals(message.getMessageProperties().getContentType())) {
                throw new InvalidCloudEventException();
            }
            JsonNode event = mapper.readTree(message.getBody());
            if (!"1.0".equals(text(event, "specversion"))
                    || !EVENT_TYPE.equals(text(event, "type"))
                    || !DATA_SCHEMA.equals(text(event, "dataschema"))
                    || !"application/json".equals(text(event, "datacontenttype"))
                    || blank(text(event, "source"))
                    || blank(text(event, "subject"))
                    || !validUuid(text(event, "correlationid"))
                    || !validInstant(text(event, "time"))) {
                throw new InvalidCloudEventException();
            }
            uuid(text(event, "id"));
            JsonNode data = event.path("data");
            UUID jobId = uuid(text(data, "jobId"));
            UUID fileId = uuid(text(data, "kycFileId"));
            UUID documentId = uuid(text(data, "documentId"));
            if (!fileId.toString().equals(text(event, "subject"))) {
                throw new InvalidCloudEventException();
            }
            DocumentType documentType = DocumentType.valueOf(text(data, "documentType"));
            String objectKey = text(data, "objectKey");
            Instant uploadedAt = Instant.parse(text(data, "uploadedAt"));
            if (!("files/" + fileId + "/" + documentId).equals(objectKey)) {
                throw new InvalidCloudEventException();
            }
            return new ProcessUploadedDocumentCommand(jobId, fileId, documentId, documentType, objectKey, uploadedAt);
        } catch (InvalidCloudEventException invalid) {
            throw invalid;
        } catch (RuntimeException invalid) {
            throw new InvalidCloudEventException();
        }
    }

    private void routeForRetryOrDeadLetter(Message message) {
        int retries = retryCount(message.getMessageProperties());
        if (retries >= MAX_RETRIES) {
            routeToDeadLetter(message, "retry-limit");
            return;
        }
        MessageProperties properties = message.getMessageProperties();
        properties.setHeader(RETRY_HEADER, retries + 1);
        properties.setExpiration("1000");
        rabbitTemplate.send(WAIT_EXCHANGE, ROUTING_KEY, message);
    }

    private void routeToDeadLetter(Message message, String category) {
        message.getMessageProperties().setHeader("x-ms02-failure", category);
        rabbitTemplate.send(DLX_EXCHANGE, ROUTING_KEY, message);
    }

    private static int retryCount(MessageProperties properties) {
        Object value = properties.getHeaders().get(RETRY_HEADER);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static UUID uuid(String value) {
        UUID parsed = UUID.fromString(value);
        if (parsed.version() != 7) {
            throw new InvalidCloudEventException();
        }
        return parsed;
    }

    private static boolean validUuid(String value) {
        try {
            uuid(value);
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static boolean validInstant(String value) {
        try {
            Instant.parse(value);
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asString();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    static final class InvalidCloudEventException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}

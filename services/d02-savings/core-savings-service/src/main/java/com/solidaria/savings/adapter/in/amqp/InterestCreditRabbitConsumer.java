package com.solidaria.savings.adapter.in.amqp;

import com.rabbitmq.client.Channel;
import com.solidaria.savings.adapter.config.RabbitTopologyConfig;
import com.solidaria.savings.application.command.ApplyInterestCreditUseCase;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.domain.MoneyCents;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumes {@code InterestCreditCommand} from MS-04 with manual acknowledgement (ADR-122). The message is acknowledged
 * only after the credit is committed or the message has been moved: a transient failure goes to the next wait queue
 * (1, 2, 5, 15 minutes), a failure that can never succeed or a fifth failure goes to the dead-letter queue. The
 * {@code commandId} makes every delivery idempotent, so a message delivered twice credits once.
 */
@Component
public class InterestCreditRabbitConsumer {

    static final String RETRY_HEADER = "x-savings-retry";
    private static final Logger LOG = LoggerFactory.getLogger(InterestCreditRabbitConsumer.class);

    private final ApplyInterestCreditUseCase applyInterest;
    private final RabbitTemplate rabbit;
    private final JsonMapper mapper;

    public InterestCreditRabbitConsumer(
            ApplyInterestCreditUseCase applyInterest, RabbitTemplate rabbit, JsonMapper mapper) {
        this.applyInterest = applyInterest;
        this.rabbit = rabbit;
        this.mapper = mapper;
    }

    @RabbitListener(queues = RabbitTopologyConfig.COMMANDS_QUEUE, ackMode = "MANUAL")
    public void consume(Message message, Channel channel, @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag)
            throws IOException {
        try {
            applyInterest.execute(toCommand(message));
            channel.basicAck(deliveryTag, false);
        } catch (RuntimeException e) {
            moveAndAck(message, channel, deliveryTag, e);
        }
    }

    ApplyInterestCreditUseCase.ApplyInterestCommand toCommand(Message message) {
        JsonNode body;
        try {
            body = mapper.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The command is not valid JSON", e);
        }
        String commandId = required(body, "commandId");
        String accountRef = required(body, "accountRef");
        JsonNode amount = body.path("amountMinorUnits");
        if (!amount.isIntegralNumber() || amount.asLong() < 0) {
            throw new IllegalArgumentException("amountMinorUnits must be an integer of 0 or more");
        }
        Instant requestedAt;
        try {
            requestedAt = Instant.parse(required(body, "requestedAt"));
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("requestedAt is not a date-time", e);
        }
        return new ApplyInterestCreditUseCase.ApplyInterestCommand(
                commandId,
                accountRef,
                null,
                MoneyCents.of(amount.asLong()),
                required(body, "currencyCode"),
                requestedAt);
    }

    private void moveAndAck(Message message, Channel channel, long deliveryTag, RuntimeException failure)
            throws IOException {
        int retries = message.getMessageProperties().getHeader(RETRY_HEADER) instanceof Integer count ? count : 0;
        boolean permanent =
                failure instanceof IllegalArgumentException || failure instanceof SavingsApplicationException;
        boolean park = permanent || retries >= RabbitTopologyConfig.WAIT_MINUTES.length;
        String exchange = park ? RabbitTopologyConfig.DEAD_LETTER_EXCHANGE : RabbitTopologyConfig.WAIT_EXCHANGE;
        String routingKey =
                park ? RabbitTopologyConfig.deadLetterRoutingKey() : RabbitTopologyConfig.waitQueue(retries);
        LOG.warn(
                "Interest credit command failed (attempt {}), moving it to {} with key {}: {}",
                retries + 1,
                exchange,
                routingKey,
                failure.getMessage());

        Message copy = MessageBuilder.fromMessage(message)
                .setHeader(RETRY_HEADER, retries + 1)
                .setHeader("x-savings-failure", String.valueOf(failure.getMessage()))
                .build();
        rabbit.send(exchange, routingKey, copy);
        // Only now is the original safe to drop; if the send failed, the exception leaves it unacknowledged
        channel.basicAck(deliveryTag, false);
    }

    private static String required(JsonNode body, String field) {
        JsonNode value = body.path(field);
        if (!value.isString() || value.asString().isBlank()) {
            throw new IllegalArgumentException("The command lacks '" + field + "'");
        }
        return value.asString();
    }
}

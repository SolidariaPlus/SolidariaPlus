package com.solidariaplus.savings.interestandcontributions.adapter.output.amqp;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestCreditPort;
import com.solidariaplus.savings.interestandcontributions.domain.interest.MonthlyCredit;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Sends InterestCreditCommand to MS-03 and waits for the broker to accept and route it. */
@Component
@PersistenceAdapter
public class RabbitInterestCreditAdapter implements InterestCreditPort {

    static final String EXCHANGE = "solidaria.jobs";
    static final String ROUTING_KEY = "core-savings-service.interest-credit";
    private static final String CURRENCY = "USD";

    private final RabbitTemplate rabbit;
    private final JsonMapper mapper;

    public RabbitInterestCreditAdapter(RabbitTemplate rabbit, JsonMapper mapper) {
        this.rabbit = rabbit;
        this.mapper = mapper;
    }

    @Override
    public void send(MonthlyCredit credit, Instant requestedAt) {
        String commandId = credit.commandId().toString();
        Map<String, Object> command = new LinkedHashMap<>();
        command.put("commandId", commandId);
        command.put("accountRef", credit.accountId().toString());
        command.put("amountMinorUnits", credit.amount().cents());
        command.put("currencyCode", CURRENCY);
        command.put("idempotencyKey", commandId);
        command.put("requestedAt", requestedAt.toString());
        Message message = MessageBuilder.withBody(mapper.writeValueAsBytes(command))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(commandId)
                .build();
        CorrelationData confirmation = new CorrelationData(commandId);
        rabbit.send(EXCHANGE, ROUTING_KEY, message, confirmation);
        try {
            CorrelationData.Confirm confirm = confirmation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirm.ack() || confirmation.getReturned() != null) {
                throw new IllegalStateException("RabbitMQ did not accept the command " + commandId);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while sending the command " + commandId, e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("RabbitMQ did not confirm the command " + commandId, e);
        }
    }
}

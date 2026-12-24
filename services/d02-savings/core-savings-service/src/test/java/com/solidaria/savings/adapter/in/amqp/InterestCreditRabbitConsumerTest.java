package com.solidaria.savings.adapter.in.amqp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.rabbitmq.client.Channel;
import com.solidaria.savings.adapter.config.RabbitTopologyConfig;
import com.solidaria.savings.application.command.ApplyInterestCreditUseCase;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.domain.MoneyCents;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

class InterestCreditRabbitConsumerTest {

    private static final String BODY = """
            {"commandId":"cmd-1","accountRef":"acc-1","amountMinorUnits":250,"currencyCode":"USD",
             "idempotencyKey":"cmd-1","requestedAt":"2026-12-11T10:00:00Z"}""";

    private ApplyInterestCreditUseCase applyInterest;
    private RabbitTemplate rabbit;
    private Channel channel;
    private InterestCreditRabbitConsumer consumer;

    @BeforeEach
    void setUp() {
        applyInterest = mock(ApplyInterestCreditUseCase.class);
        rabbit = mock(RabbitTemplate.class);
        channel = mock(Channel.class);
        consumer = new InterestCreditRabbitConsumer(
                applyInterest, rabbit, JsonMapper.builder().build());
    }

    private static Message message(String body, Integer retries) {
        MessageProperties properties = new MessageProperties();
        if (retries != null) {
            properties.setHeader(InterestCreditRabbitConsumer.RETRY_HEADER, retries);
        }
        return new Message(body.getBytes(StandardCharsets.UTF_8), properties);
    }

    @Test
    void parsesTheCommandOfMs04() {
        var command = consumer.toCommand(message(BODY, null));

        assertThat(command.commandId()).isEqualTo("cmd-1");
        assertThat(command.accountId()).isEqualTo("acc-1");
        assertThat(command.interestAmount()).isEqualTo(MoneyCents.of(250));
        assertThat(command.currencyCode()).isEqualTo("USD");
    }

    @Test
    void acknowledgesAfterTheCreditIsCommitted() throws Exception {
        consumer.consume(message(BODY, null), channel, 7L);

        verify(applyInterest).execute(any());
        verify(channel).basicAck(7L, false);
        verify(rabbit, never()).send(any(String.class), any(String.class), any(Message.class));
    }

    @Test
    void aTransientFailureGoesToTheFirstWaitQueue() throws Exception {
        doThrow(new IllegalStateException("database down")).when(applyInterest).execute(any());

        consumer.consume(message(BODY, null), channel, 7L);

        ArgumentCaptor<Message> sent = ArgumentCaptor.forClass(Message.class);
        verify(rabbit)
                .send(eq(RabbitTopologyConfig.WAIT_EXCHANGE), eq(RabbitTopologyConfig.waitQueue(0)), sent.capture());
        assertThat((Integer)
                        sent.getValue().getMessageProperties().getHeader(InterestCreditRabbitConsumer.RETRY_HEADER))
                .isEqualTo(1);
        verify(channel).basicAck(7L, false);
    }

    @Test
    void theFifthFailureGoesToTheDeadLetterQueue() throws Exception {
        doThrow(new IllegalStateException("database down")).when(applyInterest).execute(any());

        consumer.consume(message(BODY, RabbitTopologyConfig.WAIT_MINUTES.length), channel, 8L);

        verifyParked();
        verify(channel).basicAck(8L, false);
    }

    @Test
    void aRejectedCommandIsNeverRetried() throws Exception {
        doThrow(new SavingsApplicationException(Kind.ACCOUNT_NOT_FOUND, "no account"))
                .when(applyInterest)
                .execute(any());

        consumer.consume(message(BODY, null), channel, 9L);

        verifyParked();
        verify(channel).basicAck(9L, false);
    }

    @Test
    void aMalformedCommandGoesStraightToTheDeadLetterQueue() throws Exception {
        assertThatThrownBy(() -> consumer.toCommand(message("{}", null))).isInstanceOf(IllegalArgumentException.class);

        consumer.consume(message("not json", null), channel, 10L);

        verifyParked();
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }

    /** A parked command goes through the dead-letter exchange, keyed by the name of its work queue. */
    private void verifyParked() {
        verify(rabbit)
                .send(
                        eq(RabbitTopologyConfig.DEAD_LETTER_EXCHANGE),
                        eq(RabbitTopologyConfig.deadLetterRoutingKey()),
                        any(Message.class));
    }
}

package com.solidaria.savings.adapter.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Queues of the interest credit commands, laid out like every other work queue of the platform
 * ({@code infra/messaging/rabbitmq/definitions.json}, ADR-122): commands arrive through {@code solidaria.jobs}; a
 * command that fails goes through {@code solidaria.wait} to a wait queue, and when its time-to-live ends the broker
 * returns it to the work queue; after the last wait the consumer parks it in the dead-letter queue through
 * {@code solidaria.dlx}.
 *
 * <p>The broker definitions create all of this in every environment, so the service only declares it when
 * {@code savings.amqp.declare-topology} is true (tests with a bare broker); the service account of QA and Production
 * has no permission to configure the broker.
 */
@Configuration
public class RabbitTopologyConfig {

    public static final String JOBS_EXCHANGE = "solidaria.jobs";
    public static final String WAIT_EXCHANGE = "solidaria.wait";
    public static final String DEAD_LETTER_EXCHANGE = "solidaria.dlx";

    public static final String COMMANDS_QUEUE = "core-savings-service.interest-credit";
    public static final String DEAD_LETTER_QUEUE = COMMANDS_QUEUE + ".dlq";
    /** Minutes to wait before the first, second, third and fourth retry. */
    public static final int[] WAIT_MINUTES = {1, 2, 5, 15};

    public static String waitQueue(int retry) {
        return COMMANDS_QUEUE + ".wait." + WAIT_MINUTES[retry] + "m";
    }

    /** Dead-letter queues are bound to {@code solidaria.dlx} with the name of the work queue as routing key. */
    public static String deadLetterRoutingKey() {
        return COMMANDS_QUEUE;
    }

    @Bean
    @ConditionalOnProperty(name = "savings.amqp.declare-topology", havingValue = "true")
    Declarables interestCreditTopology() {
        DirectExchange jobs = new DirectExchange(JOBS_EXCHANGE);
        DirectExchange wait = new DirectExchange(WAIT_EXCHANGE);
        DirectExchange dlx = new DirectExchange(DEAD_LETTER_EXCHANGE);

        List<Declarable> all = new ArrayList<>(List.of(jobs, wait, dlx));
        Queue commands = QueueBuilder.durable(COMMANDS_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(deadLetterRoutingKey())
                .build();
        Queue dlq = QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
        all.add(commands);
        all.add(dlq);
        all.add(BindingBuilder.bind(commands).to(jobs).with(COMMANDS_QUEUE));
        all.add(BindingBuilder.bind(dlq).to(dlx).with(deadLetterRoutingKey()));

        for (int retry = 0; retry < WAIT_MINUTES.length; retry++) {
            Queue waitQueue = QueueBuilder.durable(waitQueue(retry))
                    .ttl(WAIT_MINUTES[retry] * 60_000)
                    .deadLetterExchange(JOBS_EXCHANGE)
                    .deadLetterRoutingKey(COMMANDS_QUEUE)
                    .build();
            Binding binding = BindingBuilder.bind(waitQueue).to(wait).with(waitQueue(retry));
            all.add(waitQueue);
            all.add(binding);
        }
        return new Declarables(all);
    }
}

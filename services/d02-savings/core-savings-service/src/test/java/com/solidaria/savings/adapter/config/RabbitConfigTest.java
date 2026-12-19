package com.solidaria.savings.adapter.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RabbitConfigTest {

    @Test
    void withoutAnEndpointTheSeparateSettingsAreUsed() {
        var target = RabbitConfig.Target.resolve("", "localhost", 5672, "solidaria", false);

        assertThat(target).isEqualTo(new RabbitConfig.Target("localhost", 5672, "solidaria", false));
    }

    @Test
    void anAmqpsEndpointOfParameterStoreSetsHostPortVirtualHostAndTls() {
        var target =
                RabbitConfig.Target.resolve("amqps://52.36.77.24:5671/solidaria", "localhost", 5672, "other", false);

        assertThat(target).isEqualTo(new RabbitConfig.Target("52.36.77.24", 5671, "solidaria", true));
    }

    @Test
    void thePlainEndpointOfLocalstackKeepsTlsOffAndUsesTheDefaultPort() {
        var target = RabbitConfig.Target.resolve("amqp://rabbitmq/solidaria", "x", 1, "y", true);

        assertThat(target).isEqualTo(new RabbitConfig.Target("rabbitmq", 5672, "solidaria", false));
    }

    @Test
    void anEndpointWithoutPathKeepsTheConfiguredVirtualHost() {
        var target = RabbitConfig.Target.resolve("amqps://broker:5671", "x", 1, "solidaria", false);

        assertThat(target.virtualHost()).isEqualTo("solidaria");
        assertThat(target.ssl()).isTrue();
    }
}

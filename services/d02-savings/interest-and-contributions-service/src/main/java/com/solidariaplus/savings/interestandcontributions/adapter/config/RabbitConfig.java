package com.solidariaplus.savings.interestandcontributions.adapter.config;

import java.net.URI;
import java.security.GeneralSecurityException;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 0.9.1 publisher, declared here because the Boot amqp starter configures AMQP 1.0. In QA and Production the
 * connection uses TLS and the password is an access token of MS-17.
 */
@Configuration
@PersistenceAdapter
public class RabbitConfig {

    @Bean
    CachingConnectionFactory rabbitConnectionFactory(
            @Value("${solidaria.contributions.amqp.endpoint:}") String endpoint,
            @Value("${solidaria.contributions.amqp.host:localhost}") String host,
            @Value("${solidaria.contributions.amqp.port:5672}") int port,
            @Value("${solidaria.contributions.amqp.virtual-host:solidaria}") String virtualHost,
            @Value("${solidaria.contributions.amqp.username:guest}") String username,
            @Value("${solidaria.contributions.amqp.password:guest}") String password,
            @Value("${solidaria.contributions.amqp.auth:password}") String auth,
            M2mTokenProvider token) {
        boolean tls = false;
        if (!endpoint.isBlank()) {
            // amqps://host:5671/vhost, as the platform publishes it in Parameter Store
            URI uri = URI.create(endpoint);
            tls = "amqps".equals(uri.getScheme());
            host = uri.getHost();
            port = uri.getPort() > 0 ? uri.getPort() : (tls ? 5671 : 5672);
            String path = uri.getPath().replaceFirst("^/", "");
            virtualHost = path.isEmpty() ? virtualHost : path;
        }
        CachingConnectionFactory factory = new CachingConnectionFactory(host, port);
        factory.setVirtualHost(virtualHost);
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        factory.setPublisherReturns(true);
        if ("oauth2".equals(auth)) {
            factory.getRabbitConnectionFactory().setCredentialsProvider(token);
        } else {
            factory.setUsername(username);
            factory.setPassword(password);
        }
        if (tls) {
            try {
                factory.getRabbitConnectionFactory().useSslProtocol();
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("TLS is not available for RabbitMQ", e);
            }
            factory.getRabbitConnectionFactory().enableHostnameVerification();
        }
        return factory;
    }

    @Bean
    RabbitTemplate rabbitTemplate(CachingConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMandatory(true);
        return template;
    }
}

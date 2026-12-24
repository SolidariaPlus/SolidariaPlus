package com.solidaria.savings.adapter.config;

import java.time.Clock;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * RabbitMQ (AMQP 0.9.1) client. Spring Boot 4.2 auto-configures the AMQP 1.0 client under the amqp starter, so the
 * 0.9.1 connection, template and listener factory are declared here from the {@code spring.rabbitmq} properties.
 * The connection is lazy: the application starts, and the readiness of the broker is reported by its consumers.
 *
 * <p>Three settings change by environment (see the {@code application-*.yml} profiles): locally the broker accepts the
 * administrator user on plain AMQP; in QA and Production the connection uses TLS (5671) and
 * {@code savings.amqp.auth=oauth2}, so the password is an access token of MS-17 (client credentials).
 */
@Configuration
@EnableRabbit
public class RabbitConfig {

    /** Where to connect: the host, port and virtual host, and whether the connection uses TLS. */
    record Target(String host, int port, String virtualHost, boolean ssl) {

        /**
         * {@code endpoint} ({@code amqps://host:5671/vhost}, as the platform publishes it in Parameter Store) wins
         * over the separate settings when it is present.
         */
        static Target resolve(String endpoint, String host, int port, String virtualHost, boolean ssl) {
            if (endpoint == null || endpoint.isBlank()) {
                return new Target(host, port, virtualHost, ssl);
            }
            java.net.URI uri = java.net.URI.create(endpoint);
            boolean secure = "amqps".equals(uri.getScheme());
            String path = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
            return new Target(
                    uri.getHost(),
                    uri.getPort() > 0 ? uri.getPort() : (secure ? 5671 : 5672),
                    path.isEmpty() ? virtualHost : path,
                    secure);
        }
    }

    @Bean
    ConnectionFactory rabbitConnectionFactory(
            @Value("${spring.rabbitmq.host:localhost}") String host,
            @Value("${spring.rabbitmq.port:5672}") int port,
            @Value("${spring.rabbitmq.virtual-host:solidaria}") String virtualHost,
            @Value("${spring.rabbitmq.username:guest}") String username,
            @Value("${spring.rabbitmq.password:guest}") String password,
            @Value("${spring.rabbitmq.ssl.enabled:false}") boolean sslFlag,
            @Value("${savings.amqp.endpoint:}") String endpoint,
            @Value("${savings.amqp.auth:password}") String auth,
            @Value("${savings.amqp.oauth2.token-uri:}") String tokenUri,
            @Value("${savings.amqp.oauth2.client-id:}") String clientId,
            @Value("${savings.amqp.oauth2.client-secret:}") String clientSecret,
            @Value("${savings.amqp.oauth2.scope:rabbitmq.configure:solidaria/* rabbitmq.read:solidaria/* "
                            + "rabbitmq.write:solidaria/*}")
                    String scope,
            JsonMapper mapper) {
        Target target = Target.resolve(endpoint, host, port, virtualHost, sslFlag);
        boolean ssl = target.ssl();
        CachingConnectionFactory factory = new CachingConnectionFactory(target.host(), target.port());
        factory.setVirtualHost(target.virtualHost());
        if ("oauth2".equals(auth)) {
            var source = RabbitOAuth2CredentialsProvider.clientCredentials(
                    tokenUri, clientId, clientSecret, scope, mapper, Clock.systemUTC());
            factory.getRabbitConnectionFactory()
                    .setCredentialsProvider(new RabbitOAuth2CredentialsProvider(source, Clock.systemUTC()));
        } else {
            factory.setUsername(username);
            factory.setPassword(password);
        }
        if (ssl) {
            // The certificate of the broker names its address; the trust store carries the CA of the environment
            try {
                factory.getRabbitConnectionFactory().useSslProtocol();
            } catch (java.security.GeneralSecurityException e) {
                throw new IllegalStateException("TLS is not available for the RabbitMQ connection", e);
            }
            factory.getRabbitConnectionFactory().enableHostnameVerification();
        }
        return factory;
    }

    @Bean
    RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }

    @Bean
    RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMandatory(true);
        return template;
    }

    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            @Value("${spring.rabbitmq.listener.simple.prefetch:20}") int prefetch,
            @Value("${spring.rabbitmq.listener.simple.auto-startup:true}") boolean autoStartup) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setPrefetchCount(prefetch);
        factory.setAutoStartup(autoStartup);
        return factory;
    }
}

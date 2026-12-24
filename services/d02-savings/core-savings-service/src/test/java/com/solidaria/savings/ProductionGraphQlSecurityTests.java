package com.solidaria.savings;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * The qa and prod profiles share application-aws.yml (profile group). It is read as a file because starting a context
 * with it needs AWS.
 */
class ProductionGraphQlSecurityTests {

    private final PropertySource<?> aws = load("application-aws.yml");

    @Test
    void disablesGraphiQlAndIntrospection() {
        assertThat(aws.getProperty("spring.graphql.graphiql.enabled")).isEqualTo(false);
        assertThat(aws.getProperty("spring.graphql.schema.introspection.enabled"))
                .isEqualTo(false);
    }

    @Test
    void hidesErrorDetailsAndUsesTlsToTheBrokers() {
        assertThat(aws.getProperty("server.error.include-message")).isEqualTo("never");
        assertThat(aws.getProperty("spring.kafka.security.protocol")).isEqualTo("SASL_SSL");
        assertThat(aws.getProperty("savings.amqp.auth")).isEqualTo("oauth2");
    }

    @Test
    void qaAndProdActivateTheAwsProfile() {
        PropertySource<?> main = load("application.yml");
        assertThat(main.getProperty("spring.profiles.group.qa")).isEqualTo("aws");
        assertThat(main.getProperty("spring.profiles.group.prod")).isEqualTo("aws");
    }

    private static PropertySource<?> load(String name) {
        try {
            List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(name, new ClassPathResource(name));
            return sources.get(0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/** qa and prod share application-aws.yml. It is read as a file: starting that context needs AWS. */
class ProductionSecurityTest {

    @Test
    void disablesGraphiQlAndIntrospectionAndHidesErrors() throws IOException {
        PropertySource<?> aws = load("application-aws.yml");

        assertThat(aws.getProperty("spring.graphql.graphiql.enabled")).isEqualTo(false);
        assertThat(aws.getProperty("spring.graphql.schema.introspection.enabled"))
                .isEqualTo(false);
        assertThat(aws.getProperty("server.error.include-message")).isEqualTo("never");
    }

    @Test
    void qaAndProdActivateTheAwsProfile() throws IOException {
        PropertySource<?> main = load("application.yml");

        assertThat(main.getProperty("spring.profiles.group.qa")).isEqualTo("aws");
        assertThat(main.getProperty("spring.profiles.group.prod")).isEqualTo("aws");
    }

    private static PropertySource<?> load(String name) throws IOException {
        return new YamlPropertySourceLoader()
                .load(name, new ClassPathResource(name))
                .get(0);
    }
}

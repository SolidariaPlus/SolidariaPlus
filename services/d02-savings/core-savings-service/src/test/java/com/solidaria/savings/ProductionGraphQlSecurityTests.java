package com.solidaria.savings;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("prod")
class ProductionGraphQlSecurityTests {

    @Autowired
    private Environment environment;

    @Test
    void disablesGraphiQlAndIntrospection() {
        assertThat(environment.getProperty("spring.graphql.graphiql.enabled")).isEqualTo("false");
        assertThat(environment.getProperty("spring.graphql.schema.introspection.enabled"))
                .isEqualTo("false");
    }
}

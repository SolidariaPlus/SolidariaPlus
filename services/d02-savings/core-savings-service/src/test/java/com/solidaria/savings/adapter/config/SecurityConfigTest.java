package com.solidaria.savings.adapter.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

@Tag("integration")
@SpringBootTest(
        properties = {
            "solidaria.security.jwk-set-uri=http://localhost:8080/oauth2/jwks",
            "solidaria.security.audience=solidaria-api",
            "solidaria.security.grpc.m2m-scope=savings.command"
        })
@org.springframework.test.context.ContextConfiguration(
        initializers = com.solidaria.savings.support.TestInfrastructureInitializer.class)
class SecurityConfigTest {

    @Autowired
    private Environment environment;

    @Test
    void jwkSetUriIsConfigured() {
        assertThat(environment.getProperty("solidaria.security.jwk-set-uri"))
                .isEqualTo("http://localhost:8080/oauth2/jwks");
    }

    @Test
    void audienceIsSolidariaApi() {
        assertThat(environment.getProperty("solidaria.security.audience")).isEqualTo("solidaria-api");
    }

    @Test
    void grpcM2MScopeIsConfigured() {
        assertThat(environment.getProperty("solidaria.security.grpc.m2m-scope")).isEqualTo("savings.command");
    }
}

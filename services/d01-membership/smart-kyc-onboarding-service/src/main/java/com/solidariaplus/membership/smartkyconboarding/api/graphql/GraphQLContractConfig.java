package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import graphql.language.StringValue;
import graphql.scalars.ExtendedScalars;
import graphql.schema.Coercing;
import graphql.schema.GraphQLScalarType;
import java.time.Instant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

@Configuration
public class GraphQLContractConfig {
    @Bean
    RuntimeWiringConfigurer contractScalars() {
        return wiring -> wiring.scalar(ExtendedScalars.UUID).scalar(dateTimeScalar());
    }

    private static GraphQLScalarType dateTimeScalar() {
        return GraphQLScalarType.newScalar()
                .name("DateTime")
                .coercing(new Coercing<Object, Object>() {
                    @Override
                    public Object serialize(Object value) {
                        if (value instanceof Instant instant) {
                            return instant.toString();
                        }
                        if (value instanceof String text) {
                            return Instant.parse(text).toString();
                        }
                        throw new IllegalArgumentException("DateTime value is invalid");
                    }

                    @Override
                    public Object parseValue(Object value) {
                        if (value instanceof String text) {
                            return Instant.parse(text);
                        }
                        throw new IllegalArgumentException("DateTime value is invalid");
                    }

                    @Override
                    public Object parseLiteral(Object value) {
                        if (value instanceof StringValue text) {
                            return parseValue(text.getValue());
                        }
                        throw new IllegalArgumentException("DateTime value is invalid");
                    }
                })
                .build();
    }
}

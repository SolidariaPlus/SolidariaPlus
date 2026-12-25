package com.solidariaplus.savings.interestandcontributions.adapter.config;

import graphql.scalars.ExtendedScalars;
import graphql.schema.GraphQLScalarType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

/** Scalars declared by the contract. Money ({@code Cents}, {@code Decimal}) is never floating point. */
@Configuration
public class GraphQlScalarsConfig {

    @Bean
    RuntimeWiringConfigurer scalars() {
        GraphQLScalarType cents = GraphQLScalarType.newScalar()
                .name("Cents")
                .coercing(ExtendedScalars.GraphQLLong.getCoercing())
                .build();
        GraphQLScalarType decimal = GraphQLScalarType.newScalar()
                .name("Decimal")
                .coercing(ExtendedScalars.GraphQLBigDecimal.getCoercing())
                .build();
        return wiring -> wiring.scalar(ExtendedScalars.UUID)
                .scalar(ExtendedScalars.DateTime)
                .scalar(ExtendedScalars.Date)
                .scalar(cents)
                .scalar(decimal);
    }
}

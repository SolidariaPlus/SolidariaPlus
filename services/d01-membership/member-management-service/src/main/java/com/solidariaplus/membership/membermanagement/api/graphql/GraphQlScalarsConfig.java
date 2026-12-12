package com.solidariaplus.membership.membermanagement.api.graphql;

import graphql.scalars.ExtendedScalars;
import graphql.schema.GraphQLScalarType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

/** Scalars declared by the contract. */
@Configuration
public class GraphQlScalarsConfig {

    @Bean
    public RuntimeWiringConfigurer scalars() {
        GraphQLScalarType cents = GraphQLScalarType.newScalar()
                .name("Cents")
                .coercing(ExtendedScalars.GraphQLLong.getCoercing())
                .build();
        return wiring -> wiring.scalar(ExtendedScalars.UUID)
                .scalar(ExtendedScalars.DateTime)
                .scalar(ExtendedScalars.Date)
                .scalar(cents);
    }
}

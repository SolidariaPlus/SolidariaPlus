package com.solidaria.savings;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * RNF-MNT-01: hexagonal boundaries of MS-03. The domain is pure Java; the application layer knows the domain, the
 * Spring stereotypes and transaction annotations, but no adapter and no transport or persistence technology.
 */
@ArchTag("architecture")
@AnalyzeClasses(packages = "com.solidaria.savings", importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    private static final String DOMAIN = "com.solidaria.savings.domain..";
    private static final String APPLICATION = "com.solidaria.savings.application..";
    private static final String ADAPTER = "com.solidaria.savings.adapter..";

    @ArchTest
    static final ArchRule DOMAIN_HAS_NO_FRAMEWORK_OR_OUTER_LAYER_DEPENDENCY = noClasses()
            .that()
            .resideInAPackage(DOMAIN)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..",
                    "jakarta..",
                    "javax..",
                    "io.grpc..",
                    "org.apache.kafka..",
                    "com.rabbitmq..",
                    "tools.jackson..",
                    "com.fasterxml..",
                    "java.sql..",
                    APPLICATION,
                    ADAPTER)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule APPLICATION_DEPENDS_ON_NO_ADAPTER = noClasses()
            .that()
            .resideInAPackage(APPLICATION)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(ADAPTER)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule APPLICATION_HAS_NO_TRANSPORT_OR_PERSISTENCE_TECHNOLOGY = noClasses()
            .that()
            .resideInAPackage(APPLICATION)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework.jdbc..",
                    "org.springframework.kafka..",
                    "org.springframework.amqp..",
                    "org.springframework.graphql..",
                    "org.springframework.web..",
                    "org.springframework.security..",
                    "org.springframework.batch..",
                    "org.springframework.data..",
                    "io.grpc..",
                    "org.apache.kafka..",
                    "com.rabbitmq..",
                    "java.sql..",
                    "javax.sql..",
                    "org.postgresql..",
                    "org.flywaydb..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule INBOUND_ADAPTERS_DO_NOT_REACH_OUTBOUND_ADAPTERS = noClasses()
            .that()
            .resideInAPackage("com.solidaria.savings.adapter.in..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.solidaria.savings.adapter.output..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule OUTBOUND_ADAPTERS_DO_NOT_REACH_INBOUND_ADAPTERS = noClasses()
            .that()
            .resideInAPackage("com.solidaria.savings.adapter.output..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.solidaria.savings.adapter.in..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule OUTBOUND_PORTS_ARE_INTERFACES = classes()
            .that()
            .resideInAPackage("..application.port.output..")
            .should()
            .beInterfaces()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule OUTBOUND_PORTS_HAVE_PORT_NAMES = classes()
            .that()
            .resideInAPackage("..application.port.output..")
            .should()
            .haveNameMatching(".*(Port|Repository|Publisher)")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule INBOUND_PORTS_ARE_INTERFACES_NAMED_USE_CASE = classes()
            .that()
            .resideInAPackage("..application.port.in..")
            // Request and response records nested in a port are part of its contract
            .and()
            .areTopLevelClasses()
            .should()
            .beInterfaces()
            .andShould()
            .haveSimpleNameEndingWith("UseCase")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule OUTBOUND_ADAPTERS_IMPLEMENT_A_PORT = classes()
            .that()
            .resideInAPackage("..adapter.output..")
            .and()
            .haveSimpleNameStartingWith("Jdbc")
            .should()
            .implement(com.tngtech.archunit.base.DescribedPredicate.describe(
                    "an outbound port", clazz -> clazz.getPackageName().endsWith("application.port.output")))
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule LAYERS_ARE_FREE_OF_CYCLES = slices().matching("com.solidaria.savings.(*)..")
            .should()
            .beFreeOfCycles()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule OUTBOUND_ADAPTER_PACKAGES_ARE_FREE_OF_CYCLES = slices().matching(
                    "com.solidaria.savings.adapter.output.(*)..")
            .should()
            .beFreeOfCycles()
            .allowEmptyShould(true);
}

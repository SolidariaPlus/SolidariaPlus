package com.solidariaplus.membership.smartkyconboarding;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@ArchTag("architecture")
@AnalyzeClasses(
        packages = "com.solidariaplus.membership.smartkyconboarding",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule NO_FIELD_INJECTION = NO_CLASSES_SHOULD_USE_FIELD_INJECTION.allowEmptyShould(true);

    @ArchTest
    static final ArchRule NO_JAVA_UTIL_LOGGING = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING.allowEmptyShould(true);

    @ArchTest
    static final ArchRule NO_STANDARD_STREAMS = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS.allowEmptyShould(true);

    @ArchTest
    static final ArchRule NO_GENERIC_EXCEPTIONS = NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS.allowEmptyShould(true);

    @ArchTest
    static final ArchRule NO_PACKAGE_CYCLES = slices().matching("com.solidariaplus.membership.smartkyconboarding.(*)..")
            .should()
            .beFreeOfCycles()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule DOMAIN_IS_FRAMEWORK_FREE = noClasses()
            .that()
            .resideInAPackage("..smartkyconboarding.domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..",
                    "jakarta..",
                    "javax..",
                    "com.fasterxml.jackson..",
                    "com.amazonaws..",
                    "software.amazon.awssdk..",
                    "io.awspring.cloud..",
                    "org.apache.kafka..",
                    "org.springframework.amqp..",
                    "org.apache.qpid..",
                    "com.rabbitmq..",
                    "com.google.protobuf..",
                    "io.grpc..",
                    "..smartkyconboarding.application..",
                    "..smartkyconboarding.infrastructure..",
                    "..smartkyconboarding.api..");

    @ArchTest
    static final ArchRule APPLICATION_DEPENDS_ONLY_ON_DOMAIN = noClasses()
            .that()
            .resideInAPackage("..smartkyconboarding.application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..smartkyconboarding.infrastructure..", "..smartkyconboarding.api..");

    @ArchTest
    static final ArchRule APPLICATION_LAYER_IS_FRAMEWORK_FREE = noClasses()
            .that()
            .resideInAPackage("..smartkyconboarding.application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..",
                    "jakarta..",
                    "javax..",
                    "io.micrometer..",
                    "software.amazon.awssdk..",
                    "com.amazonaws..",
                    "io.grpc..",
                    "com.google.protobuf..");

    @ArchTest
    static final ArchRule API_DOES_NOT_REACH_INFRASTRUCTURE = noClasses()
            .that()
            .resideInAPackage("..smartkyconboarding.api..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..smartkyconboarding.infrastructure..");
}

package com.solidariaplus.tellertreasury.vaultreconciliation;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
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
        packages = "com.solidariaplus.tellertreasury.vaultreconciliation",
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
    static final ArchRule NO_PACKAGE_CYCLES = slices().matching(
                    "com.solidariaplus.tellertreasury.vaultreconciliation.(*)..")
            .should()
            .beFreeOfCycles()
            .allowEmptyShould(true);

    /** web|messaging -> service -> repository|client -> model; config wires everything. */
    @ArchTest
    static final ArchRule LAYERS = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .withOptionalLayers(true)
            .layer("Config")
            .definedBy("..vaultreconciliation.config..")
            .layer("Web")
            .definedBy("..vaultreconciliation.web..")
            .layer("Messaging")
            .definedBy("..vaultreconciliation.messaging..")
            .layer("Service")
            .definedBy("..vaultreconciliation.service..")
            .layer("Client")
            .definedBy("..vaultreconciliation.client..")
            .layer("Repository")
            .definedBy("..vaultreconciliation.repository..")
            .whereLayer("Web")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Messaging")
            .mayOnlyBeAccessedByLayers("Config")
            .whereLayer("Service")
            .mayOnlyBeAccessedByLayers("Web", "Messaging", "Config")
            .whereLayer("Client")
            .mayOnlyBeAccessedByLayers("Service", "Config")
            .whereLayer("Repository")
            .mayOnlyBeAccessedByLayers("Service", "Config");
}

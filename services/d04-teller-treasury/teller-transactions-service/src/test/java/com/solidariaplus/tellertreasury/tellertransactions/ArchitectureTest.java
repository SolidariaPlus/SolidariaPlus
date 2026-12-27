package com.solidariaplus.tellertreasury.tellertransactions;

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
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;

@ArchTag("architecture")
@AnalyzeClasses(
        packages = "com.solidariaplus.tellertreasury.tellertransactions",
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
                    "com.solidariaplus.tellertreasury.tellertransactions.(*)..")
            .should()
            .beFreeOfCycles()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule DOMAIN_IS_PURE_JAVA = ArchRuleDefinition.classes()
            .that()
            .resideInAPackage("..tellertransactions.domain..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..tellertransactions.domain..", "")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule APPLICATION_DOES_NOT_KNOW_ADAPTERS = ArchRuleDefinition.noClasses()
            .that()
            .resideInAPackage("..tellertransactions.application..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..tellertransactions.adapter..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule APPLICATION_IS_PURE_JAVA = ArchRuleDefinition.classes()
            .that()
            .resideInAPackage("..tellertransactions.application..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..tellertransactions.application..", "..tellertransactions.domain..", "")
            .allowEmptyShould(true);
}

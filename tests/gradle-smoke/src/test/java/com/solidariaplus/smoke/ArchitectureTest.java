package com.solidariaplus.smoke;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@ArchTag("architecture")
@AnalyzeClasses(packages = "com.solidariaplus.smoke", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule PRODUCTION_CODE_DOES_NOT_USE_TEST_LIBRARIES =
            noClasses().should().dependOnClassesThat().resideInAnyPackage("org.junit..", "org.assertj..");
}

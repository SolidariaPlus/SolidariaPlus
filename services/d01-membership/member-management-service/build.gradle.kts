plugins {
    id("solidaria.spring-boot-service")
}

dependencies {
    implementation(project(":security"))
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.postgresql)
    runtimeOnly(libs.flyway.database.postgresql)
    implementation(libs.spring.boot.starter.kafka)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.spring.cloud.aws.starter.s3)
    implementation(libs.spring.cloud.aws.starter.secrets.manager)
    implementation(libs.spring.cloud.aws.starter.parameter.store)
    implementation(libs.spring.boot.starter.graphql)
    implementation(libs.graphql.java.extended.scalars)
    implementation(libs.pdfbox)
    implementation(libs.commons.csv)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.aspectj)
    implementation(libs.bundles.observability)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.graphql.test)
    testImplementation(libs.spring.security.test)
    testImplementation(libs.bundles.testcontainers)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.archunit.junit5)
    testImplementation(libs.json.schema.validator)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// The published contract is the schema the service serves: one source, no copy in src.
tasks.named<ProcessResources>("processResources") {
    from(rootProject.layout.projectDirectory.file("contracts/graphql/member-management.graphql")) {
        into("graphql")
        // Spring for GraphQL loads *.graphqls files.
        rename { it.replace(".graphql", ".graphqls") }
    }
}

// Contract tests read the definitions of the repository, and run again when one of them changes.
val contracts = rootProject.layout.projectDirectory.dir("contracts")

tasks.withType<Test>().configureEach {
    inputs.dir(contracts).withPathSensitivity(PathSensitivity.RELATIVE)
    // The infrastructure tests read the broker and bucket definitions.
    inputs
        .dir(rootProject.layout.projectDirectory.dir("infra/messaging"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs
        .files(
            rootProject.layout.projectDirectory.asFileTree
                .matching { include("infra/terraform/**/main.tf") },
        ).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("contracts.dir", contracts.asFile.absolutePath)
}

val domainCoverage =
    tasks.register<JacocoCoverageVerification>("domainCoverage") {
        description = "Requires 80 % line coverage of the domain layer (RNF-MNT-02)."
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        dependsOn(tasks.named("test"))
        mustRunAfter("unitTest", "integrationTest", "contractTest")
        executionData.setFrom(
            layout.buildDirectory.files(
                "jacoco/test.exec",
                "jacoco/unitTest.exec",
                "jacoco/integrationTest.exec",
                "jacoco/contractTest.exec",
            ),
        )
        sourceDirectories.setFrom(
            sourceSets.main
                .get()
                .allJava.srcDirs,
        )
        classDirectories.setFrom(
            sourceSets.main.get().output.classesDirs.asFileTree.matching {
                include("**/membermanagement/domain/**")
            },
        )
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    minimum = "0.80".toBigDecimal()
                }
            }
        }
    }

tasks.named("check") {
    dependsOn(domainCoverage)
}

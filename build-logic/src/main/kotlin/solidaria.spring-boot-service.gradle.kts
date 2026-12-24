// Deployable Spring Boot microservice (services/<domain>/<service>).
import org.gradle.accessors.dm.LibrariesForLibs

plugins {
    id("solidaria.java-conventions")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

val libs = the<LibrariesForLibs>()

// Tomcat 11.0.27 (Spring Boot 4.2.0) has CVE-2026-118028; drop once the BOM manages 11.0.29+.
extra["tomcat.version"] = "11.0.29"

// BOMs in addition to Spring Boot's: each service declares the modules it needs
// (e.g. libs.spring.cloud.aws.starter.sqs, libs.bundles.resilience, libs.spring.boot.starter.flyway) without a version.
dependencyManagement {
    imports {
        mavenBom(libs.spring.cloud.aws.bom.get().toString())
        mavenBom(libs.resilience4j.bom.get().toString())
        mavenBom(libs.testcontainers.bom.get().toString())
    }
    // Security overrides of versions managed by the BOMs (Trivy HIGH findings).
    // Remove each one once the Spring Boot BOM manages that version or a newer one.
    dependencies {
        dependency("at.yawk.lz4:lz4-java:1.11.4")
        dependency("org.xerial.snappy:snappy-java:1.1.10.9")
        dependency("com.graphql-java:graphql-java:26.2")
    }
}

dependencies {
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.bundles.observability)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.bundles.testcontainers)
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Fixed artifact name so the Dockerfile is identical across services
tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    archiveFileName = "app.jar"
}

tasks.named<Jar>("jar") {
    enabled = false
}

// 80 % line coverage of the whole service, without configuration classes (KAN-96).
// -PcoverageMinimum lowers it only for release slices that do not carry their integration tests yet.
val coverageMinimum = providers.gradleProperty("coverageMinimum").orElse("0.80")
val overallCoverage =
    tasks.register<JacocoCoverageVerification>("overallCoverage") {
        description = "Requires 80 % line coverage of the service, excluding configuration."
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
        sourceDirectories.setFrom(sourceSets.main.get().allJava.srcDirs)
        classDirectories.setFrom(
            sourceSets.main.get().output.classesDirs.asFileTree.matching {
        exclude("**/config/**", "**/contract/**", "**/*Application.class")
            },
        )
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    minimum = coverageMinimum.get().toBigDecimal()
                }
            }
        }
    }

tasks.named("check") {
    dependsOn(overallCoverage)
}

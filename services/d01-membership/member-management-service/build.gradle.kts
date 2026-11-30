plugins {
    id("solidaria.spring-boot-service")
}

dependencyManagement {
    imports {
        mavenBom(
            libs.spring.cloud.aws.bom
                .get()
                .toString(),
        )
    }
}

dependencies {
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.postgresql)
    runtimeOnly(libs.flyway.database.postgresql)
    implementation(libs.spring.boot.starter.kafka)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.spring.cloud.aws.starter.s3)
    implementation(libs.spring.boot.starter.graphql)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.aspectj)
    implementation(libs.bouncycastle.bcprov)
    implementation(libs.bundles.observability)
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.bundles.testcontainers)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.testcontainers.localstack)
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
}

plugins {
    id("solidaria.spring-boot-service")
    id("com.google.protobuf") version "0.10.0"
}

dependencies {
    implementation(project(":security"))

    // GraphQL API
    implementation(libs.spring.boot.starter.graphql)
    implementation(libs.graphql.java.extended.scalars)

    // gRPC / Protobuf
    implementation(libs.protobuf.java)
    implementation(libs.grpc.protobuf)
    implementation(libs.grpc.stub)
    implementation(libs.grpc.api)
    implementation(libs.grpc.netty.shaded)
    implementation(libs.proto.google.common)
    protobuf(libs.proto.google.common)

    // Messaging: Spring AMQP (RabbitMQ jobs) + Spring Kafka (events)
    implementation(libs.spring.boot.starter.amqp)
    implementation(libs.spring.boot.starter.rabbitmq)
    implementation(libs.spring.rabbit)
    implementation(libs.spring.boot.starter.kafka)

    // AWS: DynamoDB Enhanced, S3, KMS, Textract, Rekognition, Encryption SDK
    implementation(libs.aws.sdk.dynamodb)
    implementation(libs.aws.enhanced.dynamodb)
    implementation(libs.spring.cloud.aws.starter.dynamodb)
    implementation(libs.aws.sdk.s3)
    implementation(libs.aws.sdk.textract)
    implementation(libs.aws.sdk.rekognition)
    implementation(libs.aws.sdk.bedrockruntime)
    implementation(libs.aws.sdk.kms)
    implementation(libs.spring.cloud.aws.starter.s3)
    // Secrets and parameters of the local/qa/prod profiles (spring.config.import aws-secretsmanager: / aws-ssm:).
    implementation(libs.spring.cloud.aws.starter.secrets.manager)
    implementation(libs.spring.cloud.aws.starter.parameter.store)
    implementation(libs.aws.encryption.sdk.java)
    implementation(libs.aws.cryptographic.material.providers)

    // Resilience4j
    implementation(libs.bundles.resilience)

    // Observability bundle (actuator, prometheus, otel tracing) + Sentry
    implementation(libs.bundles.observability)
    implementation(libs.sentry.spring.boot.starter)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.graphql.test)
    testImplementation(libs.spring.security.test)
    testImplementation(libs.bundles.testcontainers)
    testImplementation(libs.testcontainers.localstack)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.archunit.junit5)
    testImplementation(libs.json.schema.validator)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Publish the GraphQL contract as *.graphqls on the classpath (Spring for GraphQL convention).
tasks.named<ProcessResources>("processResources") {
    from(rootProject.layout.projectDirectory.file("contracts/graphql/smart-kyc-onboarding.graphql")) {
        into("graphql")
        rename { it.replace(".graphql", ".graphqls") }
    }
}

// Compile Protobuf contracts from contracts/proto/ into generated sources.
protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:3.25.5"
    }
    plugins {
        create("grpc") {
            artifact = "io.grpc:protoc-gen-grpc-java:1.66.0"
        }
    }
}

// The protobuf plugin tasks hold Project references, so they cannot be stored in the configuration cache.
tasks.withType<com.google.protobuf.gradle.GenerateProtoTask>().configureEach {
    notCompatibleWithConfigurationCache("protobuf plugin holds Project references")
}

sourceSets {
    main {
        proto {
            srcDir(rootProject.layout.projectDirectory.dir("contracts/proto"))
        }
    }
}

// Contract tests read the definitions of the repository.
val contracts = rootProject.layout.projectDirectory.dir("contracts")

tasks.named<Test>("test") {
    inputs.dir(contracts).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs
        .dir(rootProject.layout.projectDirectory.dir("infra/messaging"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("contracts.dir", contracts.asFile.absolutePath)
}

// Exclude generated Protobuf sources from Checkstyle (they follow protobuf conventions, not the repo style).
tasks.named<Checkstyle>("checkstyleMain") {
    source = project.fileTree("src/main/java")
}
tasks.named<Checkstyle>("checkstyleTest") {
    source = project.fileTree("src/test/java")
}

// 80 % line coverage of the domain layer (RNF-MNT-02).
val domainCoverage =
    tasks.register<JacocoCoverageVerification>("domainCoverage") {
        description = "Requires 80 % line coverage of the domain layer (RNF-MNT-02)."
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        dependsOn(tasks.named("test"))
        executionData.setFrom(layout.buildDirectory.file("jacoco/test.exec"))
        sourceDirectories.setFrom(
            sourceSets.main
                .get()
                .allJava.srcDirs,
        )
        classDirectories.setFrom(
            sourceSets.main.get().output.classesDirs.asFileTree.matching {
                include("**/smartkyconboarding/domain/**")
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

// Overall coverage (RNF-MNT-02) measures hand-written code only: protobuf/gRPC generated classes are excluded.
val handWrittenGrpc =
    setOf("GrpcSecurityContext", "KycGrpcSecurityInterceptor", "KycReviewGrpcService", "M2mTokenDecoder")
tasks.named<JacocoCoverageVerification>("overallCoverage") {
    // The class filter below is a script lambda, which the configuration cache cannot serialize.
    notCompatibleWithConfigurationCache("class filter captures the build script")
    classDirectories.setFrom(
        sourceSets.main.get().output.classesDirs.asFileTree.matching {
            exclude("com/google/**", "**/config/**", "**/*Application.class")
            exclude {
                val path = it.path
                !it.isDirectory &&
                    path.contains("/api/grpc/") &&
                    path.substringAfterLast('/').substringBefore('$').substringBefore('.') !in handWrittenGrpc
            }
        },
    )
}

tasks.named("check") {
    dependsOn(domainCoverage)
}

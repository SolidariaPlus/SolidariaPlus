plugins {
    id("solidaria.spring-boot-service")
    id("com.google.protobuf")
}

val grpcVersion = "1.76.0"
val protobufVersion = "4.33.1"
val contracts = rootProject.layout.projectDirectory.dir("contracts")
val protoDirectory = contracts.dir("proto")
val graphqlSchema = contracts.file("graphql/core-savings.graphql")
val asyncApiSchema = contracts.file("asyncapi/core-savings.asyncapi.yaml")
val windows = System.getProperty("os.name").startsWith("Windows")
val npx = if (windows) listOf("cmd", "/c", "npx") else listOf("npx")
val bufBreakingRef = providers.gradleProperty("bufBreakingRef").orElse("HEAD^")

dependencies {
    implementation(project(":security"))
    implementation(libs.spring.boot.starter.graphql)
    implementation(libs.graphql.java.extended.scalars)
    implementation(libs.sentry.spring.boot.starter)
    implementation("org.springframework.grpc:spring-grpc-spring-boot-starter:1.0.3")
    implementation(libs.spring.cloud.aws.starter.secrets.manager)
    implementation(libs.spring.cloud.aws.starter.parameter.store)
    implementation(libs.spring.boot.starter.kafka)
    implementation(libs.spring.boot.starter.amqp)
    // Boot 4.2's amqp starter configures the AMQP 1.0 client; the 0.9.1 client is wired in RabbitConfig
    implementation("org.springframework.amqp:spring-rabbit")
    implementation(libs.spring.boot.starter.batch)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.postgresql)
    implementation(libs.flyway.database.postgresql)

    implementation("com.google.protobuf:protobuf-java:$protobufVersion")
    implementation("io.grpc:grpc-protobuf:$grpcVersion")
    implementation("io.grpc:grpc-stub:$grpcVersion")
    // Same release as the grpc-core that the Spring Boot BOM resolves; an older transport fails at start-up
    runtimeOnly("io.grpc:grpc-netty-shaded:1.84.1")
    compileOnly("javax.annotation:javax.annotation-api:1.3.2")
    constraints {
        // CVE-2026-102554: grpc-services still brings 33.6.0
        implementation("com.google.guava:guava:33.7.2-jre")
    }

    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.testcontainers.rabbitmq)
    testImplementation(libs.jqwik)
    testImplementation("org.awaitility:awaitility")
    testImplementation(libs.json.schema.validator)
}

// The protobuf plugin does not support the configuration cache yet
tasks.withType<com.google.protobuf.gradle.GenerateProtoTask>().configureEach {
    notCompatibleWithConfigurationCache("The protobuf Gradle plugin keeps Project references")
}

// The Protobuf contract is the one source of the gRPC API: its classes are generated, never copied into src.
sourceSets {
    main {
        proto {
            srcDir(protoDirectory)
        }
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:$protobufVersion"
    }
    plugins {
        create("grpc") {
            artifact = "io.grpc:protoc-gen-grpc-java:$grpcVersion"
        }
    }
    generateProtoTasks {
        all().configureEach {
            plugins {
                maybeCreate("grpc")
            }
        }
    }
}

// The published GraphQL contract is the schema the service serves. Spring for GraphQL loads *.graphqls files.
tasks.named<ProcessResources>("processResources") {
    from(graphqlSchema) {
        into("graphql")
        rename { it.replace(".graphql", ".graphqls") }
    }
}

tasks.named<Checkstyle>("checkstyleMain") {
    setSource(fileTree("src/main/java"))
}

tasks.named<Checkstyle>("checkstyleTest") {
    setSource(fileTree("src/test/java"))
}

val bufLint =
    tasks.register<Exec>("bufLint") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Lints the Core Savings Protobuf contract."
        commandLine(
            npx +
                listOf(
                    "--yes",
                    "--package=@bufbuild/buf@1.76.0",
                    "buf",
                    "lint",
                    protoDirectory.asFile.absolutePath,
                ),
        )
    }

val bufBreaking =
    tasks.register<Exec>("bufBreaking") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Checks the Core Savings Protobuf contract for breaking changes."
        commandLine("node", rootProject.file("scripts/buf-breaking.mjs").absolutePath, bufBreakingRef.get())
    }

val graphqlInspector =
    tasks.register<Exec>("graphqlInspector") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Parses the Core Savings GraphQL schema with GraphQL Inspector."
        commandLine(
            npx +
                listOf(
                    "--yes",
                    "--package=@graphql-inspector/cli@6.0.6",
                    "--package=graphql@16.11.0",
                    "graphql-inspector",
                    "diff",
                    graphqlSchema.asFile.absolutePath,
                    graphqlSchema.asFile.absolutePath,
                ),
        )
    }

val asyncApiValidate =
    tasks.register<Exec>("asyncApiValidate") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Validates the Core Savings AsyncAPI contract."
        commandLine(
            npx +
                listOf(
                    "--yes",
                    "--package=@asyncapi/cli@6.3.1",
                    "asyncapi",
                    "validate",
                    asyncApiSchema.asFile.absolutePath,
                ),
        )
    }

tasks.named("check") {
    dependsOn(bufLint, bufBreaking, graphqlInspector, asyncApiValidate)
}

// The inbound adapters (KAN-134) are still being wired, so the 80 % rule of the whole service is replaced by the
// gate of KAN-136: 85 % of lines and branches of the domain and the application layer.
tasks.named("overallCoverage") {
    enabled = false
}

val domainApplicationCoverage =
    tasks.register<JacocoCoverageVerification>("domainApplicationCoverage") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Requires 85 % line and branch coverage of the domain and application packages."
        dependsOn(tasks.named("test"))
        executionData.setFrom(layout.buildDirectory.file("jacoco/test.exec"))
        sourceDirectories.setFrom(
            sourceSets.main
                .get()
                .allJava.srcDirs,
        )
        classDirectories.setFrom(
            sourceSets.main.get().output.classesDirs.asFileTree.matching {
                include("com/solidaria/savings/domain/**", "com/solidaria/savings/application/**")
            },
        )
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    minimum = "0.85".toBigDecimal()
                }
                limit {
                    counter = "BRANCH"
                    minimum = "0.85".toBigDecimal()
                }
            }
        }
    }

tasks.named("check") {
    dependsOn(domainApplicationCoverage)
}

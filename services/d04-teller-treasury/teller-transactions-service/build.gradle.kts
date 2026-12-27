plugins {
    id("solidaria.spring-boot-service")
    id("com.google.protobuf")
}

val grpcVersion = "1.76.0"
val protobufVersion = "4.33.1"
val contracts = rootProject.layout.projectDirectory.dir("contracts")
val protoDirectory = contracts.dir("proto")
val graphqlSchema = contracts.file("graphql/teller-transactions.graphql")
val asyncApiSchema = contracts.file("asyncapi/teller-transactions.asyncapi.yaml")
val windows = System.getProperty("os.name").startsWith("Windows")
val npx = if (windows) listOf("cmd", "/c", "npx") else listOf("npx")

dependencies {
    implementation(project(":security"))
    implementation(libs.spring.boot.starter.graphql)
    implementation(libs.spring.boot.starter.kafka)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.postgresql)
    implementation(libs.spring.cloud.aws.starter.secrets.manager)
    implementation(libs.spring.cloud.aws.starter.parameter.store)
    implementation(libs.bundles.resilience)
    implementation(libs.graphql.java.extended.scalars)
    implementation(libs.sentry.spring.boot.starter)
    implementation("org.springframework.grpc:spring-grpc-spring-boot-starter:1.0.3")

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

    testImplementation(libs.json.schema.validator)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation("org.awaitility:awaitility")
}

// The protobuf plugin does not support the configuration cache yet
tasks.withType<com.google.protobuf.gradle.GenerateProtoTask>().configureEach {
    notCompatibleWithConfigurationCache("The protobuf Gradle plugin keeps Project references")
}

// MS-08 serves no gRPC: these are the client stubs of MS-03, MS-04 and MS-07, generated from their contracts.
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

val graphqlInspector =
    tasks.register<Exec>("graphqlInspector") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Parses the Teller Transactions GraphQL schema with GraphQL Inspector."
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
        description = "Validates the Teller Transactions AsyncAPI contract."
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
                include(
                    "com/solidariaplus/tellertreasury/tellertransactions/domain/**",
                    "com/solidariaplus/tellertreasury/tellertransactions/application/**",
                )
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
    dependsOn(graphqlInspector, asyncApiValidate, domainApplicationCoverage)
}

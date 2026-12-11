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
}

dependencies {
    implementation(project(":security"))
    implementation(libs.spring.boot.starter.graphql)
    implementation(libs.sentry.spring.boot.starter)
    implementation("org.springframework.grpc:spring-grpc-spring-boot-starter:1.0.3")

    implementation("com.google.protobuf:protobuf-java:$protobufVersion")
    implementation("io.grpc:grpc-protobuf:$grpcVersion")
    implementation("io.grpc:grpc-stub:$grpcVersion")
    runtimeOnly("io.grpc:grpc-netty-shaded:$grpcVersion")
    compileOnly("javax.annotation:javax.annotation-api:1.3.2")
}

tasks.named<Checkstyle>("checkstyleMain") {
    setSource(fileTree("src/main/java"))
}

tasks.named<Checkstyle>("checkstyleTest") {
    setSource(fileTree("src/test/java"))
}

tasks.withType<com.google.protobuf.gradle.GenerateProtoTask>().configureEach {
    notCompatibleWithConfigurationCache("The Protobuf Gradle plugin does not support Gradle configuration cache.")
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

// Scaffold de contratos sin lógica de negocio: coverage verification no aplica aún.
tasks.named("overallCoverage") {
    enabled = false
}

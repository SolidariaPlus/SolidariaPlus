plugins {
    id("solidaria.spring-boot-service")
}

val contracts = rootProject.layout.projectDirectory.dir("contracts")
val graphqlSchema = contracts.file("graphql/vault-reconciliation.graphql")
val asyncApiSchema = contracts.file("asyncapi/vault-reconciliation.asyncapi.yaml")
val windows = System.getProperty("os.name").startsWith("Windows")
val npx = if (windows) listOf("cmd", "/c", "npx") else listOf("npx")

dependencies {
    implementation(project(":security"))
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.graphql)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.postgresql)
    implementation(libs.spring.boot.starter.kafka)
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.spring.cloud.aws.starter.secrets.manager)
    implementation(libs.spring.cloud.aws.starter.parameter.store)
    implementation(libs.sentry.spring.boot.starter)
    implementation(libs.graphql.java.extended.scalars)

    testImplementation(libs.json.schema.validator)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation("org.awaitility:awaitility")
}

// The published GraphQL contract is the schema the service serves. Spring for GraphQL loads *.graphqls files.
tasks.named<ProcessResources>("processResources") {
    from(graphqlSchema) {
        into("graphql")
        rename { it.replace(".graphql", ".graphqls") }
    }
}

val graphqlInspector =
    tasks.register<Exec>("graphqlInspector") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Parses the Vault Reconciliation GraphQL schema with GraphQL Inspector."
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
        description = "Validates the Vault Reconciliation AsyncAPI contract."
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
    dependsOn(graphqlInspector, asyncApiValidate)
}

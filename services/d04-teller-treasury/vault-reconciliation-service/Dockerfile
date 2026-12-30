# MS-09 · vault-reconciliation-service · Java 21 / Spring Boot
# Build context: repository root
#   docker build -f services/d04-teller-treasury/vault-reconciliation-service/Dockerfile -t solidariaplus/vault-reconciliation-service .

FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace
COPY gradlew settings.gradle.kts gradle.properties ./
COPY gradle gradle
COPY build-logic build-logic
COPY libs libs
COPY contracts/graphql contracts/graphql
COPY services/d04-teller-treasury/vault-reconciliation-service services/d04-teller-treasury/vault-reconciliation-service
RUN chmod +x gradlew && ./gradlew :vault-reconciliation-service:bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app app
COPY --from=builder /workspace/services/d04-teller-treasury/vault-reconciliation-service/build/libs/app.jar app.jar
USER 10001:10001
EXPOSE 8089
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]

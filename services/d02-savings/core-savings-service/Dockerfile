# MS-03 · core-savings-service · Java 21 / Spring Boot
# Build context: repository root
#   docker build -f services/d02-savings/core-savings-service/Dockerfile -t solidariaplus/core-savings-service .

FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace
COPY gradlew settings.gradle.kts gradle.properties ./
COPY build.gradle.kts ./
COPY gradle gradle
COPY build-logic build-logic
COPY libs libs
COPY contracts contracts
COPY services/d02-savings/core-savings-service services/d02-savings/core-savings-service
RUN chmod +x gradlew && ./gradlew :core-savings-service:bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get -y --no-install-recommends upgrade && rm -rf /var/lib/apt/lists/*
RUN rm -f /usr/bin/pebble
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app app
COPY --from=builder /workspace/services/d02-savings/core-savings-service/build/libs/app.jar app.jar
USER 10001:10001
EXPOSE 8083
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]

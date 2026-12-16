FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace
COPY gradlew settings.gradle.kts gradle.properties ./
COPY gradle gradle
COPY build-logic build-logic
COPY libs libs
COPY services/d07-identity/identity-access-service services/d07-identity/identity-access-service
RUN chmod +x gradlew && ./gradlew :identity-access-service:bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
# Fixed OS packages that the base image does not carry yet (Trivy).
RUN apt-get update && apt-get -y --no-install-recommends upgrade && rm -rf /var/lib/apt/lists/*
# The base image brings pebble, which nothing here runs and apt cannot update (not a package).
RUN rm -f /usr/bin/pebble
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app app
COPY --from=builder /workspace/services/d07-identity/identity-access-service/build/libs/app.jar app.jar
USER 10001:10001
EXPOSE 8097
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]

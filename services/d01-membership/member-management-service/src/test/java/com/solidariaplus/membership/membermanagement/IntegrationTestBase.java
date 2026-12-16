package com.solidariaplus.membership.membermanagement;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * The service with real PostgreSQL, Valkey and Kafka. A local JWKS endpoint stands for MS-17 and
 * signs ES256 access tokens with its claims. The containers are shared by all integration tests.
 */
@Tag("integration")
@SpringBootTest
abstract class IntegrationTestBase {
    static final String ISSUER = "https://identity.test/auth";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> VALKEY =
            new GenericContainer<>("valkey/valkey:8.1.3-alpine").withExposedPorts(6379);

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    /** S3 compatible server that enforces signatures and private buckets, which a mock would not. */
    static final GenericContainer<?> OBJECT_STORE = new GenericContainer<>("versity/versitygw:v1.0.18")
            .withEnv("ROOT_ACCESS_KEY", "testaccesskey")
            .withEnv("ROOT_SECRET_KEY", "testsecretkey")
            .withCommand("--port", ":7070", "--region", "us-west-2", "posix", "/tmp")
            .withExposedPorts(7070)
            .waitingFor(Wait.forHttp("/").forPort(7070).forStatusCode(403));

    static final String CERTIFICATES_BUCKET = "contribution-certificates";
    static final String RESTRICTED_LISTS_BUCKET = "restricted-lists";

    private static final ECKey SIGNING_KEY = signingKey();
    private static final HttpServer JWKS = jwksServer();

    static {
        POSTGRES.start();
        VALKEY.start();
        KAFKA.start();
        OBJECT_STORE.start();
        try (S3Client s3 = S3Client.builder()
                .endpointOverride(URI.create(objectStoreUrl()))
                .region(Region.US_WEST_2)
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create("testaccesskey", "testsecretkey")))
                .forcePathStyle(true)
                .build()) {
            s3.createBucket(bucket -> bucket.bucket(CERTIFICATES_BUCKET));
            s3.createBucket(bucket -> bucket.bucket(RESTRICTED_LISTS_BUCKET));
        }
    }

    static String objectStoreUrl() {
        return "http://" + OBJECT_STORE.getHost() + ":" + OBJECT_STORE.getMappedPort(7070);
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String key = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
        String bidxKey = Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes());
        registry.add("app.encryption.key", () -> key);
        registry.add("app.encryption.blind-index-key", () -> bidxKey);
        registry.add("app.outbox.poll-interval", () -> "200ms");
        registry.add("solidaria.security.issuer-uri", () -> ISSUER);
        registry.add(
                "solidaria.security.jwk-set-uri",
                () -> "http://localhost:" + JWKS.getAddress().getPort() + "/jwks");
        registry.add("spring.cloud.aws.credentials.access-key", () -> "testaccesskey");
        registry.add("spring.cloud.aws.credentials.secret-key", () -> "testsecretkey");
        registry.add("spring.cloud.aws.s3.endpoint", IntegrationTestBase::objectStoreUrl);
        registry.add("spring.cloud.aws.s3.path-style-access-enabled", () -> "true");
        registry.add("app.certificates.generation-interval", () -> "500ms");
        registry.add("app.screening.poll-interval", () -> "500ms");
        registry.add("management.tracing.sampling.probability", () -> "0");
    }

    /** An access token as MS-17 issues it: {@code roles}, {@code fn}, {@code mid} and {@code sid}. */
    static String accessToken(UUID subject, String sessionId, List<String> roles, UUID memberId) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience("solidaria-api")
                .subject(subject.toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(600)))
                .claim("roles", roles)
                .claim("sid", sessionId);
        if (memberId != null) {
            claims.claim("mid", memberId.toString());
        }
        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256)
                        .keyID(SIGNING_KEY.getKeyID())
                        .build(),
                claims.build());
        try {
            token.sign(new ECDSASigner(SIGNING_KEY));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return token.serialize();
    }

    private static ECKey signingKey() {
        try {
            return new ECKeyGenerator(Curve.P_256).keyID("test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer jwksServer() {
        try {
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

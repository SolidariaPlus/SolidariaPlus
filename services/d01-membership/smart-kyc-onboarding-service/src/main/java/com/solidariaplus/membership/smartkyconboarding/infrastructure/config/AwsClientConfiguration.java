package com.solidariaplus.membership.smartkyconboarding.infrastructure.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.rekognition.RekognitionClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.textract.TextractClient;

@Configuration(proxyBeanMethods = false)
public class AwsClientConfiguration {
    @Bean
    @ConditionalOnMissingBean
    DynamoDbEnhancedClient dynamoDbEnhancedClient(DynamoDbClient dynamoDbClient) {
        return DynamoDbEnhancedClient.builder().dynamoDbClient(dynamoDbClient).build();
    }

    @Bean
    @ConditionalOnMissingBean
    KmsClient kycKmsClient(
            @Value("${app.kms.region:${spring.cloud.aws.region.static:us-west-2}}") String region,
            @Value("${spring.cloud.aws.endpoint:}") String endpoint,
            AwsCredentialsProvider credentials) {
        var builder = KmsClient.builder().region(Region.of(region)).credentialsProvider(credentials);
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    S3Client kycS3Client(
            AppProperties properties,
            @Value("${spring.cloud.aws.endpoint:}") String endpoint,
            @Value("${spring.cloud.aws.s3.path-style-access-enabled:false}") boolean pathStyle,
            AwsCredentialsProvider credentials) {
        var builder = S3Client.builder()
                .region(Region.of(properties.getStorage().getRegion()))
                .credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(pathStyle)
                        .build())
                .overrideConfiguration(configuration -> configuration
                        .apiCallTimeout(Duration.ofSeconds(15))
                        .apiCallAttemptTimeout(Duration.ofSeconds(8)));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    S3Presigner kycS3Presigner(
            AppProperties properties,
            @Value("${spring.cloud.aws.endpoint:}") String endpoint,
            @Value("${spring.cloud.aws.s3.path-style-access-enabled:false}") boolean pathStyle,
            AwsCredentialsProvider credentials) {
        var builder = S3Presigner.builder()
                .region(Region.of(properties.getStorage().getRegion()))
                .credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(pathStyle)
                        .build());
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    TextractClient kycTextractClient(
            AppProperties properties, @Value("${spring.cloud.aws.endpoint:}") String endpoint) {
        var builder =
                TextractClient.builder().region(Region.of(properties.getAi().getRegion()));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    RekognitionClient kycRekognitionClient(
            AppProperties properties, @Value("${spring.cloud.aws.endpoint:}") String endpoint) {
        var builder =
                RekognitionClient.builder().region(Region.of(properties.getAi().getRegion()));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    BedrockRuntimeClient kycBedrockRuntimeClient(
            AppProperties properties, @Value("${spring.cloud.aws.endpoint:}") String endpoint) {
        var builder = BedrockRuntimeClient.builder()
                .region(Region.of(properties.getAi().getRegion()))
                .overrideConfiguration(configuration -> configuration
                        .apiCallTimeout(Duration.ofSeconds(25))
                        .apiCallAttemptTimeout(Duration.ofSeconds(10)));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean(AwsCredentialsProvider.class)
    AwsCredentialsProvider awsCredentialsProvider(
            @Value("${spring.cloud.aws.credentials.access-key:}") String accessKey,
            @Value("${spring.cloud.aws.credentials.secret-key:}") String secretKey) {
        if (!accessKey.isBlank() && !secretKey.isBlank()) {
            return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        }
        return DefaultCredentialsProvider.create();
    }
}

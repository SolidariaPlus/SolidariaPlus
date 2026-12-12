package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.rekognition.RekognitionClient;
import software.amazon.awssdk.services.rekognition.model.CompareFacesRequest;
import software.amazon.awssdk.services.rekognition.model.Image;

@Component
public class RekognitionAdapter {
    static final String DEPENDENCY = "Rekognition";

    private final RekognitionClient rekognition;
    private final AiResilience resilience;

    public RekognitionAdapter(RekognitionClient rekognition, AiResilience resilience) {
        this.rekognition = rekognition;
        this.resilience = resilience;
    }

    public Double compareFaces(byte[] sourceBytes, byte[] targetBytes) {
        if (sourceBytes == null || sourceBytes.length == 0 || targetBytes == null || targetBytes.length == 0) {
            throw new IllegalArgumentException("Both face images are required");
        }
        return resilience.execute(DEPENDENCY, () -> {
            var response = rekognition.compareFaces(CompareFacesRequest.builder()
                    .sourceImage(Image.builder()
                            .bytes(SdkBytes.fromByteArray(sourceBytes))
                            .build())
                    .targetImage(Image.builder()
                            .bytes(SdkBytes.fromByteArray(targetBytes))
                            .build())
                    .similarityThreshold(0f)
                    .build());
            return response.faceMatches().stream()
                    .map(match -> match.similarity() / 100.0)
                    .max(Double::compareTo)
                    .orElse(0.0);
        });
    }
}

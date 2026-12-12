package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.AnalyzeDocumentRequest;
import software.amazon.awssdk.services.textract.model.Document;
import software.amazon.awssdk.services.textract.model.FeatureType;

@Component
public class TextractAdapter {
    private final TextractClient textract;
    private final AiResilience resilience;

    public TextractAdapter(TextractClient textract, AiResilience resilience) {
        this.textract = textract;
        this.resilience = resilience;
    }

    public byte[] analyzeDocument(byte[] documentBytes) {
        if (documentBytes == null || documentBytes.length == 0) {
            throw new IllegalArgumentException("Document bytes are required");
        }
        return resilience.execute("Textract", () -> {
            var response = textract.analyzeDocument(AnalyzeDocumentRequest.builder()
                    .document(Document.builder()
                            .bytes(SdkBytes.fromByteArray(documentBytes))
                            .build())
                    .featureTypes(FeatureType.FORMS, FeatureType.TABLES)
                    .build());
            String lines = response.blocks().stream()
                    .filter(block -> block.blockTypeAsString().equals("LINE") && block.text() != null)
                    .map(block -> block.text().strip())
                    .filter(value -> !value.isBlank())
                    .collect(Collectors.joining("\n"));
            if (lines.isBlank()) {
                throw new AiTransientException("Textract returned no readable document text", null);
            }
            return lines.getBytes(StandardCharsets.UTF_8);
        });
    }
}

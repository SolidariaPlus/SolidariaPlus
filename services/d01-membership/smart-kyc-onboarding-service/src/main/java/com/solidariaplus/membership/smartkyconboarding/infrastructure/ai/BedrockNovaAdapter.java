package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

import com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.ContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ConversationRole;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.DocumentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.DocumentFormat;
import software.amazon.awssdk.services.bedrockruntime.model.DocumentSource;
import software.amazon.awssdk.services.bedrockruntime.model.ImageBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ImageFormat;
import software.amazon.awssdk.services.bedrockruntime.model.ImageSource;
import software.amazon.awssdk.services.bedrockruntime.model.InferenceConfiguration;
import software.amazon.awssdk.services.bedrockruntime.model.Message;

/** Amazon Nova Lite adapter using Bedrock's Converse API; request and response bodies are never logged. */
@Component
public class BedrockNovaAdapter {
    static final String DEPENDENCY = "Bedrock Nova Lite";

    private final BedrockRuntimeClient bedrock;
    private final AiResilience resilience;
    private final String modelId;

    public BedrockNovaAdapter(BedrockRuntimeClient bedrock, AiResilience resilience, AppProperties properties) {
        this.bedrock = bedrock;
        this.resilience = resilience;
        this.modelId = properties.getAi().getBedrockModelId();
    }

    public String extractFields(String prompt, byte[] documentBytes) {
        if (prompt == null || prompt.isBlank() || documentBytes == null || documentBytes.length == 0) {
            throw new IllegalArgumentException("A prompt and document are required");
        }
        return resilience.execute(DEPENDENCY, () -> {
            List<ContentBlock> content = new ArrayList<>();
            content.add(ContentBlock.builder().text(prompt).build());
            content.add(documentContent(documentBytes));
            var request = ConverseRequest.builder()
                    .modelId(modelId)
                    .messages(Message.builder()
                            .role(ConversationRole.USER)
                            .content(content)
                            .build())
                    .inferenceConfig(InferenceConfiguration.builder()
                            .maxTokens(1200)
                            .temperature(0f)
                            .build())
                    .build();
            return bedrock.converse(request).output().message().content().stream()
                    .map(block -> block.text())
                    .filter(text -> text != null && !text.isBlank())
                    .findFirst()
                    .orElseThrow(() -> new AiTransientException("Nova Lite returned no text content", null));
        });
    }

    private static ContentBlock documentContent(byte[] bytes) {
        if (isPdf(bytes)) {
            return ContentBlock.builder()
                    .document(DocumentBlock.builder()
                            .format(DocumentFormat.PDF)
                            .name("kyc-document")
                            .source(DocumentSource.builder()
                                    .bytes(SdkBytes.fromByteArray(bytes))
                                    .build())
                            .build())
                    .build();
        }
        ImageFormat format = imageFormat(bytes);
        return ContentBlock.builder()
                .image(ImageBlock.builder()
                        .format(format)
                        .source(ImageSource.builder()
                                .bytes(SdkBytes.fromByteArray(bytes))
                                .build())
                        .build())
                .build();
    }

    private static boolean isPdf(byte[] bytes) {
        return bytes.length >= 5
                && bytes[0] == '%'
                && bytes[1] == 'P'
                && bytes[2] == 'D'
                && bytes[3] == 'F'
                && bytes[4] == '-';
    }

    private static ImageFormat imageFormat(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8) {
            return ImageFormat.JPEG;
        }
        if (bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return ImageFormat.PNG;
        }
        throw new IllegalArgumentException("Nova Lite supports PDF, JPEG, or PNG documents only");
    }
}

package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.AnalyzeDocumentRequest;

class AiResilienceTest {
    @Test
    void retriesFailuresThenOpensCircuitWithoutReturningFabricatedPayload() {
        AiResilience resilience = new AiResilience(Duration.ofSeconds(2));
        AtomicInteger calls = new AtomicInteger();
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                assertThatThrownBy(() -> resilience.execute("provider", () -> {
                            calls.incrementAndGet();
                            throw new IllegalStateException("provider unavailable");
                        }))
                        .isInstanceOf(AiTransientException.class);
            }

            assertThat(resilience.isCircuitOpen()).isTrue();
            assertThatThrownBy(() -> resilience.execute("provider", () -> "fake-success"))
                    .isInstanceOf(AiTransientException.class);
            assertThat(calls).hasValue(4);
        } finally {
            resilience.shutdown();
        }
    }

    @Test
    void anOutageOfOneDependencyDoesNotOpenTheCircuitOfAnother() {
        AiResilience resilience = new AiResilience(Duration.ofSeconds(2));
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                assertThatThrownBy(() -> resilience.execute("Textract", () -> {
                            throw new IllegalStateException("down");
                        }))
                        .isInstanceOf(AiTransientException.class);
            }

            assertThat(resilience.isCircuitOpen("Textract")).isTrue();
            assertThat(resilience.isCircuitOpen("Bedrock Nova Lite")).isFalse();
            assertThat(resilience.execute("Bedrock Nova Lite", () -> "ok")).isEqualTo("ok");
        } finally {
            resilience.shutdown();
        }
    }

    @Test
    void timeoutIsTypedAndDoesNotProduceAResult() {
        AiResilience resilience = new AiResilience(Duration.ofMillis(20));
        try {
            assertThatThrownBy(() -> resilience.execute("slow-provider", () -> {
                        Thread.sleep(250);
                        return "late-result";
                    }))
                    .isInstanceOf(AiTransientException.class)
                    .hasMessageContaining("deadline");
        } finally {
            resilience.shutdown();
        }
    }

    @Test
    void textractSdkErrorsPropagateAsTypedTransientFailures() {
        TextractClient client = mock(TextractClient.class);
        when(client.analyzeDocument(any(AnalyzeDocumentRequest.class)))
                .thenThrow(new IllegalStateException("Textract unavailable"));
        AiResilience resilience = new AiResilience(Duration.ofSeconds(2));
        TextractAdapter adapter = new TextractAdapter(client, resilience);

        try {
            assertThatThrownBy(() -> adapter.analyzeDocument(new byte[] {1, 2, 3}))
                    .isInstanceOf(AiTransientException.class);
            verify(client, times(2)).analyzeDocument(any(AnalyzeDocumentRequest.class));
        } finally {
            resilience.shutdown();
        }
    }
}

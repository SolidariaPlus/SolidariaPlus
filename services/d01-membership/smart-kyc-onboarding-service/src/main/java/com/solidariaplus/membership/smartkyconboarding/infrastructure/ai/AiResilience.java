package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** Shared retry, circuit-breaker and deadline policy for blocking AWS AI SDK calls. */
@Component
public class AiResilience {
    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(30);
    private final Duration callTimeout;
    private final ConcurrentHashMap<String, CircuitBreaker> circuitBreakers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Retry> retries = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(8);

    public AiResilience() {
        this(CALL_TIMEOUT);
    }

    AiResilience(Duration callTimeout) {
        this.callTimeout = callTimeout;
    }

    /** One breaker per dependency, so a Textract outage does not close Nova Lite, Rekognition or S3. */
    private CircuitBreaker breakerFor(String dependency) {
        return circuitBreakers.computeIfAbsent(
                dependency,
                name -> CircuitBreaker.of(
                        "smartKycAi-" + name,
                        CircuitBreakerConfig.custom()
                                .failureRateThreshold(50)
                                .minimumNumberOfCalls(4)
                                .slidingWindowSize(8)
                                .waitDurationInOpenState(Duration.ofSeconds(15))
                                .recordException(AiTransientException.class::isInstance)
                                .build()));
    }

    private Retry retryFor(String dependency) {
        return retries.computeIfAbsent(
                dependency,
                name -> Retry.of(
                        "smartKycAi-" + name,
                        RetryConfig.custom()
                                .maxAttempts(2)
                                .waitDuration(Duration.ofMillis(150))
                                .retryOnException(AiTransientException.class::isInstance)
                                .build()));
    }

    public <T> T execute(String dependency, Callable<T> operation) {
        Supplier<T> supplier = () -> {
            try {
                return operation.call();
            } catch (AiTransientException exception) {
                throw exception;
            } catch (Exception exception) {
                throw new AiTransientException(dependency + " request failed", exception);
            }
        };
        Supplier<T> decorated = Retry.decorateSupplier(
                retryFor(dependency), CircuitBreaker.decorateSupplier(breakerFor(dependency), supplier));
        CompletableFuture<T> result = CompletableFuture.supplyAsync(decorated, executor);
        try {
            return result.get(callTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            result.cancel(true);
            throw new AiTransientException(dependency + " request exceeded its deadline", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AiTransientException(dependency + " request was interrupted", exception);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof AiTransientException transientException) {
                throw transientException;
            }
            throw new AiTransientException(dependency + " request failed", cause);
        }
    }

    /** True when the named dependency's circuit is open. */
    public boolean isCircuitOpen(String dependency) {
        CircuitBreaker breaker = circuitBreakers.get(dependency);
        return breaker != null && breaker.getState() == CircuitBreaker.State.OPEN;
    }

    /** True when any dependency's circuit is open. */
    public boolean isCircuitOpen() {
        return circuitBreakers.values().stream().anyMatch(b -> b.getState() == CircuitBreaker.State.OPEN);
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}

package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

/** Signals that an AI provider failed transiently and the caller should run its fallback path. */
public final class AiTransientException extends RuntimeException {
    public AiTransientException(String message, Throwable cause) {
        super(message, cause);
    }
}

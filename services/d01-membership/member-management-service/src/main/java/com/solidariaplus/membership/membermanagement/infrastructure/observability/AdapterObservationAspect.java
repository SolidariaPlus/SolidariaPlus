package com.solidariaplus.membership.membermanagement.infrastructure.observability;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class AdapterObservationAspect {

    private final ObservationRegistry observationRegistry;
    private final MemberManagementMetrics metrics;

    public AdapterObservationAspect(ObservationRegistry observationRegistry, MemberManagementMetrics metrics) {
        this.observationRegistry = observationRegistry;
        this.metrics = metrics;
    }

    @Around("within(com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter..*)"
            + " || within(com.solidariaplus.membership.membermanagement.infrastructure.cache..*)")
    // The advice rethrows whatever the adapter throws, Errors included.
    @SuppressWarnings("checkstyle:IllegalCatch")
    public Object observeAdapterOperation(ProceedingJoinPoint invocation) throws Throwable {
        Observation observation = Observation.createNotStarted("member_management.adapter", observationRegistry)
                .lowCardinalityKeyValue(
                        "adapter", invocation.getTarget().getClass().getSimpleName())
                .lowCardinalityKeyValue("operation", invocation.getSignature().getName())
                .start();
        try (Observation.Scope ignored = observation.openScope()) {
            return invocation.proceed();
        } catch (Throwable failure) {
            if (invocation.getTarget().getClass().getPackageName().contains(".persistence.adapter")) {
                metrics.recordDependencyFailure("aurora", "persistence");
            }
            observation.error(new IllegalStateException("Adapter operation failed"));
            throw failure;
        } finally {
            observation.stop();
        }
    }
}

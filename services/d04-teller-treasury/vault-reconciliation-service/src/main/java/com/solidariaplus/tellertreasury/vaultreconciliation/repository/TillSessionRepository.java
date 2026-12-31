package com.solidariaplus.tellertreasury.vaultreconciliation.repository;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.TillSession;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface TillSessionRepository extends JpaRepository<TillSession, UUID> {

    Optional<TillSession> findByTellerSubAndStatus(String tellerSub, SessionStatus status);

    Optional<TillSession> findFirstByTellerSubAndStatusOrderByClosedAtDesc(String tellerSub, SessionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TillSession> findBySessionIdAndTellerSub(UUID sessionId, String tellerSub);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TillSession> findBySessionId(UUID sessionId);
}

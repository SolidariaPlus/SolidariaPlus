package com.solidariaplus.tellertreasury.vaultreconciliation.repository;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.OpeningAuthorization;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OpeningAuthorizationRepository extends JpaRepository<OpeningAuthorization, UUID> {

    /** Granted after that instant and not used by any session yet. */
    @Query("select a from OpeningAuthorization a where a.tellerSub = :teller and a.authorizedAt > :after"
            + " and not exists (select 1 from TillSession s where s.openingAuthorizationId = a.authorizationId)"
            + " order by a.authorizedAt limit 1")
    Optional<OpeningAuthorization> findUnused(String teller, Instant after);
}

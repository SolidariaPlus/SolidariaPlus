package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import java.util.Optional;

public interface SessionReplicaPort {

    void save(TillSession session);

    Optional<TillSession> findById(SessionId id);

    /** The newest one, without locking it. */
    Optional<TillSession> findOpenByTeller(Subject teller);

    /** Locked until the unit of work ends, so that cash checks do not race. */
    Optional<TillSession> lockOpenByTeller(Subject teller);
}

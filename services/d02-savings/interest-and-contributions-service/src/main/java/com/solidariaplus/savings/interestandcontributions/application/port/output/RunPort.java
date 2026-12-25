package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.util.Optional;

/** Runs and their checkpoint (RF-04-14). */
public interface RunPort {

    Optional<Run> find(RunType type, String key);

    void save(Run run);
}

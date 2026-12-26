package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.run.Run;

/** Metrics and alarms of the runs. */
public interface RunMonitorPort {

    void completed(Run run);

    /** A repeated instruction for a completed run. */
    void noEffect(Run run);

    void failed(Run run, RuntimeException cause);

    void warning(String message);
}

package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

/** Settles PENDING and UNRESOLVED transactions (RF-08-05). */
public interface ResolveUncertainUseCase {

    void resolve();
}

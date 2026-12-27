package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.kafka;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;

final class BrokenRules {

    private BrokenRules() {}

    /** Something not found may still arrive: retry. Any other rule never changes. */
    static void run(Runnable work) {
        try {
            work.run();
        } catch (DomainException e) {
            if (e.code() == DomainException.Code.NOT_FOUND) {
                throw e;
            }
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }
}

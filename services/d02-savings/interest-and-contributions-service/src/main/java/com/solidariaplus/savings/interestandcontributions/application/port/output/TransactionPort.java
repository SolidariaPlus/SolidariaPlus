package com.solidariaplus.savings.interestandcontributions.application.port.output;

import java.util.function.Supplier;

/** One database transaction; everything written inside is committed or rolled back together. */
public interface TransactionPort {

    <T> T inTransaction(Supplier<T> work);

    default void run(Runnable work) {
        inTransaction(() -> {
            work.run();
            return null;
        });
    }
}

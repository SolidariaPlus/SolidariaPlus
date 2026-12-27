package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import java.util.function.Supplier;

/** One database transaction. */
public interface UnitOfWorkPort {

    <T> T execute(Supplier<T> work);

    default void run(Runnable work) {
        execute(() -> {
            work.run();
            return null;
        });
    }
}

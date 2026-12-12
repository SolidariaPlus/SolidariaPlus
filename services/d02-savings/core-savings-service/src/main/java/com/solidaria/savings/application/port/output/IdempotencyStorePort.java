package com.solidaria.savings.application.port.output;

import com.solidaria.savings.application.IdempotencyRecord;
import java.util.Optional;

public interface IdempotencyStorePort {

    boolean exists(String key);

    Optional<IdempotencyRecord> get(String key);

    /** Stores the record; if the key already exists the first record is kept. */
    void save(String key, IdempotencyRecord record);
}

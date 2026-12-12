package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import java.io.Serial;

/**
 * A record that no retry can fix: it goes straight to the dead-letter topic. The message names the
 * faulty field and never holds a value of the record.
 */
public class InvalidEventException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidEventException(String reason) {
        super(reason);
    }
}

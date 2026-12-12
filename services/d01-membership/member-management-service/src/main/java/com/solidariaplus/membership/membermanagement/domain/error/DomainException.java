package com.solidariaplus.membership.membermanagement.domain.error;

/** Business rule violation identified by a contract error code. */
public class DomainException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final ErrorCode code;

    public DomainException(ErrorCode code) {
        super(code.message());
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}

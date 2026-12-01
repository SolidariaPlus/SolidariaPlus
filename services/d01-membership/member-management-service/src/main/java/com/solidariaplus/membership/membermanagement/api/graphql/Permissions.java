package com.solidariaplus.membership.membermanagement.api.graphql;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

/** Permission per operation (KAN-15 D-01 section 1.3), evaluated on the server by method security. */
final class Permissions {
    static final String MEMBER = "hasRole('MEMBER')";
    static final String TELLER = "hasRole('TELLER')";
    static final String BOARD = "hasRole('BOARD')";
    static final String TELLER_OR_BOARD = "hasAnyRole('TELLER', 'BOARD')";
    static final String STAFF_READERS = "hasAnyRole('TELLER', 'BOARD', 'ACCOUNTANT')";
    static final String COMPLIANCE_DELEGATE = "hasRole('BOARD') and hasAuthority('FN_COMPLIANCE')";
    /** Staff, or the member asking about their own record (claim {@code mid} of MS-17). */
    static final String TELLER_BOARD_OR_OWNER = "hasAnyRole('TELLER', 'BOARD')"
            + " or (hasRole('MEMBER') and #memberId.toString() == principal.claims['mid'])";

    private Permissions() {}

    static UUID memberIdOf(Jwt token) {
        String memberId = token.getClaimAsString("mid");
        if (memberId == null) {
            throw new AccessDeniedException("The token belongs to no member");
        }
        return UUID.fromString(memberId);
    }
}

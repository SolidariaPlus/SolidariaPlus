package com.solidariaplus.membership.membermanagement.api.graphql;

import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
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

    /** Who is asking and under which role, from the same authorities that authorized the call. */
    static Actor actorOf(Authentication caller) {
        List<String> authorities = caller.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        String role = Stream.of("TELLER", "BOARD", "MEMBER")
                .filter(candidate -> authorities.contains("ROLE_" + candidate))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("The token has no role for this operation"));
        return new Actor(caller.getName(), role);
    }

    static UUID memberIdOf(Jwt token) {
        String memberId = token.getClaimAsString("mid");
        if (memberId == null) {
            throw new AccessDeniedException("The token belongs to no member");
        }
        return UUID.fromString(memberId);
    }
}

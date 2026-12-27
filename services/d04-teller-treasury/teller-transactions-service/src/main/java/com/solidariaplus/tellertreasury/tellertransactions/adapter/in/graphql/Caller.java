package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.graphql;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.ViewerRole;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

/** Who calls, always taken from the token and never from an argument. */
final class Caller {

    private Caller() {}

    static Subject subject(Jwt jwt) {
        return new Subject(jwt.getSubject());
    }

    static MemberId member(Jwt jwt) {
        String memberId = jwt.getClaimAsString("mid");
        if (memberId == null) {
            throw new AccessDeniedException("The token does not identify a member");
        }
        return new MemberId(UUID.fromString(memberId));
    }

    static Viewer viewer(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        if (roles.contains("BOARD")) {
            return new Viewer(ViewerRole.BOARD, null);
        }
        if (roles.contains("TELLER")) {
            return new Viewer(ViewerRole.TELLER, null);
        }
        return new Viewer(ViewerRole.MEMBER, member(jwt));
    }
}

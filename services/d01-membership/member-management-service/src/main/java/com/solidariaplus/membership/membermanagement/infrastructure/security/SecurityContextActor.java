package com.solidariaplus.membership.membermanagement.infrastructure.security;

import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.port.output.CurrentActorPort;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Reads the caller from the access token; consumers and schedulers act as the service. */
@Component
public class SecurityContextActor implements CurrentActorPort {
    private static final Actor SERVICE = new Actor("member-management-service", "SYSTEM");

    @Override
    public Actor current() {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        if (caller == null || !caller.isAuthenticated()) {
            return SERVICE;
        }
        List<String> authorities = caller.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        String role = Stream.of("TELLER", "BOARD", "MEMBER")
                .filter(candidate -> authorities.contains("ROLE_" + candidate))
                .findFirst()
                .orElse("UNKNOWN");
        return new Actor(caller.getName(), role);
    }
}

package com.solidariaplus.membership.smartkyconboarding.api.grpc;

import org.springframework.security.oauth2.jwt.Jwt;

@FunctionalInterface
public interface M2mTokenDecoder {
    Jwt decode(String token);
}

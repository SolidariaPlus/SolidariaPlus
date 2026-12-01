package com.solidariaplus.membership.membermanagement.api.graphql;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Opaque cursor over the member number. */
final class Cursors {
    private Cursors() {}

    static String encode(String memberNumber) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(memberNumber.getBytes(StandardCharsets.UTF_8));
    }

    static String decode(String cursor) {
        if (cursor == null) {
            return null;
        }
        try {
            return new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
    }
}

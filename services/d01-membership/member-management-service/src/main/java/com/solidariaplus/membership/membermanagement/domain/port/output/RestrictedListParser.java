package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedEntry;
import java.util.List;

public interface RestrictedListParser {
    /** Throws InvalidRestrictedListException when the file cannot be screened. */
    List<RestrictedEntry> parse(byte[] content);
}

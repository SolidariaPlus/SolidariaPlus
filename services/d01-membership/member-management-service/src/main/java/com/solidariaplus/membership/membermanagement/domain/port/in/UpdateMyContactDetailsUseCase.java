package com.solidariaplus.membership.membermanagement.domain.port.in;

import com.solidariaplus.membership.membermanagement.domain.model.ContactDetails;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;

public interface UpdateMyContactDetailsUseCase {
    Member updateMyContactDetails(MemberId memberId, ContactDetails contactDetails, Instant changedAt);
}

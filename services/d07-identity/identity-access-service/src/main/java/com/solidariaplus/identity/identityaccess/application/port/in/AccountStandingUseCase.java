package com.solidariaplus.identity.identityaccess.application.port.in;

import com.solidariaplus.identity.identityaccess.domain.model.vo.SubjectId;

public interface AccountStandingUseCase {

    /** Whether the subject is a member whose account was disabled because the membership ended. */
    boolean isDisabledMember(SubjectId sub);
}

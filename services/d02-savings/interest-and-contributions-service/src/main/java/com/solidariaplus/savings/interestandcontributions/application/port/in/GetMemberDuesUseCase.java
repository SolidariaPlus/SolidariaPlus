package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import java.util.List;
import java.util.UUID;

/** Outstanding dues of a member, oldest first (RF-04-11, RF-04-12). */
public interface GetMemberDuesUseCase {

    record MemberDues(List<Due> dues, MoneyCents totalOutstanding, ArrearsStatus arrears) {}

    MemberDues get(UUID memberId);
}

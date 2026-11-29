package com.solidariaplus.membership.membermanagement.domain.port.in;

import com.solidariaplus.membership.membermanagement.domain.model.CertificateNumber;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.time.LocalDate;

public interface AdmitMemberUseCase {
    Member admitMember(
            MemberId memberId, CertificateNumber certificateNumber, LocalDate admissionDate, Instant admittedAt);
}

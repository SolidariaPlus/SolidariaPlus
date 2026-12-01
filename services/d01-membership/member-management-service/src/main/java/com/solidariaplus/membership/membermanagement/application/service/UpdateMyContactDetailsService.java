package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A member changes their own contact details; the change is recorded without values (RF-01-11). */
@Service
@Transactional
public class UpdateMyContactDetailsService {
    private final MemberChanges changes;
    private final EncryptionService encryption;
    private final AuditTrail audit;
    private final Clock clock;

    public UpdateMyContactDetailsService(
            MemberChanges changes, EncryptionService encryption, AuditTrail audit, Clock clock) {
        this.changes = changes;
        this.encryption = encryption;
        this.audit = audit;
        this.clock = clock;
    }

    /** A {@code null} value keeps the current one; at least one value is required. */
    public Member update(UUID memberId, String phone, String email, String address) {
        if (phone == null && email == null && address == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
        Member member = changes.load(memberId);
        member.updateContact(
                encryption.encrypt(phone), encryption.encrypt(email), encryption.encrypt(address), clock.instant());
        changes.save(member);
        audit.member("CONTACT_DETAILS_CHANGED", memberId);
        return member;
    }
}

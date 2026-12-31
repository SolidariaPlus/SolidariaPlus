package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.BusinessRuleException;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.OpeningAuthorization;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionDifference;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.TillSession;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.OpeningAuthorizationRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.SessionDifferenceRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.TillSessionRepository;
import com.solidariaplus.tellertreasury.vaultreconciliation.repository.VaultRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Differences and openings that need a second person. */
@Service
@Transactional
public class BoardControlService {

    private final SessionDifferenceRepository differences;
    private final TillSessionRepository sessions;
    private final OpeningAuthorizationRepository authorizations;
    private final VaultRepository vaults;
    private final Clock clock;

    public BoardControlService(
            SessionDifferenceRepository differences,
            TillSessionRepository sessions,
            OpeningAuthorizationRepository authorizations,
            VaultRepository vaults,
            Clock clock) {
        this.differences = differences;
        this.sessions = sessions;
        this.authorizations = authorizations;
        this.vaults = vaults;
        this.clock = clock;
    }

    public SessionDifference acknowledge(String boardSub, UUID differenceId, String note) {
        requireText(note);
        SessionDifference difference = differences
                .findByDifferenceId(differenceId)
                .orElseThrow(
                        () -> new BusinessRuleException(BusinessRuleException.Code.NOT_FOUND, "Unknown difference"));
        TillSession session = sessions.getReferenceById(difference.sessionId());
        difference.acknowledge(boardSub, session.tellerSub(), note.strip(), clock.instant());
        session.acknowledgeDifference();
        return difference;
    }

    public OpeningAuthorization authorizeOpening(String boardSub, String teller, String reason) {
        requireText(reason);
        // Same lock as an opening, so two authorizations cannot be granted at once
        vaults.findFirstByOrderByName();
        TillSession pending = sessions.findFirstByTellerSubAndStatusOrderByClosedAtDesc(
                        teller, SessionStatus.DIFFERENCE_PENDING_ACKNOWLEDGEMENT)
                .orElseThrow(() -> new BusinessRuleException(
                        BusinessRuleException.Code.VALIDATION_FAILED, "The teller has no pending difference"));
        if (authorizations.findUnused(teller, pending.closedAt()).isPresent()) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.ALREADY_RESOLVED, "An unused authorization already exists");
        }
        return authorizations.save(OpeningAuthorization.grant(teller, reason.strip(), boardSub, clock.instant()));
    }

    private static void requireText(String text) {
        if (text.isBlank()) {
            throw new BusinessRuleException(BusinessRuleException.Code.VALIDATION_FAILED, "A text is required");
        }
    }
}

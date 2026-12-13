package com.solidariaplus.membership.smartkyconboarding.application.service;

import com.solidariaplus.membership.smartkyconboarding.application.command.DecideBondCommand;
import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.observability.KycMetrics;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.DecideBondUseCase;
import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondCertified;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondRejected;
import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondReasonCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.ClockPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import com.solidariaplus.membership.smartkyconboarding.domain.service.KycFileDomainService;
import java.time.Instant;
import java.util.List;

public final class DecideBondService implements DecideBondUseCase {
    private final KycFileDomainService kycFiles;
    private final KycFileRepositoryPort repository;
    private final IdGeneratorPort idGenerator;
    private final CurrentActorPort currentActor;
    private final ClockPort clock;
    private final KycMetrics metrics;

    public DecideBondService(
            KycFileDomainService kycFiles,
            KycFileRepositoryPort repository,
            IdGeneratorPort idGenerator,
            CurrentActorPort currentActor,
            ClockPort clock,
            KycMetrics metrics) {
        this.kycFiles = kycFiles;
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.currentActor = currentActor;
        this.clock = clock;
        this.metrics = metrics;
    }

    @Override
    public KycFileDto decide(
            java.util.UUID kycFileId, String bondType, String decision, List<String> reasonCodes, String actorSub) {
        return decide(new DecideBondCommand(kycFileId, bondType, decision, reasonCodes, actorSub));
    }

    @Override
    public KycFileDto decide(DecideBondCommand command) {
        String subject = command.actorSub() == null
                ? currentActor.actorSub().orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Actor required"))
                : command.actorSub();
        ActorRole role = currentActor
                .actorRole()
                .map(DecideBondService::parseRole)
                .orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "Board role required"));
        if (role != ActorRole.BOARD) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Board role required");
        }

        KycFile current = kycFiles.requireExists(command.kycFileId());
        if (current.opinion() != null && current.opinion().decision() != null) {
            throw new DomainException(ErrorCode.BOND_ALREADY_DECIDED, "Bond opinion is final");
        }
        Instant at = clock.now();
        BondType bondType = parse(BondType.class, command.bondType());
        BondDecision decision = parse(BondDecision.class, command.decision());
        if (current.opinion() == null || current.opinion().proposal().bondType() != bondType) {
            throw new DomainException(ErrorCode.BOND_NOT_CERTIFIABLE, "Decision bond type does not match the proposal");
        }
        KycFile proposed = current;
        if (command.reasonCodes() != null && !command.reasonCodes().isEmpty()) {
            List<BondReasonCode> reasons = command.reasonCodes().stream()
                    .map(code -> parse(BondReasonCode.class, code))
                    .toList();
            BondOpinion opinion = current.opinion();
            if (opinion == null) {
                throw new DomainException(
                        ErrorCode.BOND_NOT_CERTIFIABLE, "A bond proposal is required before decision");
            }
            proposed = current.proposeBond(
                    BondOpinion.proposed(opinion.proposal(), opinion.ruleSetVersion(), reasons, opinion.proposedAt()),
                    at);
        }
        KycFile decided = proposed.decideBond(decision, subject, at);
        DomainEvent event = decision == BondDecision.CERTIFIED
                ? new BondCertified(idGenerator.newUuidV7(), current.memberId(), current.fileId(), bondType, at)
                : new BondRejected(
                        idGenerator.newUuidV7(),
                        current.memberId(),
                        current.fileId(),
                        decided.opinion().reasonCodes().getFirst(),
                        at);
        AuditRecord audit = new AuditRecord(
                idGenerator.newUuidV7(),
                "ACTION",
                decision == BondDecision.CERTIFIED ? "BOND_CERTIFIED" : "BOND_REJECTED",
                subject,
                role,
                "KycFile",
                current.fileId(),
                "SUCCESS",
                at);
        KycFile saved;
        try {
            saved = repository.saveDecisionWithEvents(decided, event, audit, current.version());
        } catch (DomainException exception) {
            if (exception.errorCode() == ErrorCode.CONCURRENT_MODIFICATION) {
                KycFile latest = kycFiles.requireExists(current.fileId());
                if (latest.opinion() != null && latest.opinion().decision() != null) {
                    throw new DomainException(ErrorCode.BOND_ALREADY_DECIDED, "Bond opinion is final");
                }
            }
            throw exception;
        }
        if (decision == BondDecision.CERTIFIED) {
            metrics.bondCertified();
        } else {
            metrics.bondRejected(decided.opinion().reasonCodes().getFirst().name());
        }
        return KycFileDtoMapper.from(saved);
    }

    private static ActorRole parseRole(String role) {
        try {
            return ActorRole.valueOf(role);
        } catch (IllegalArgumentException exception) {
            throw new DomainException(ErrorCode.FORBIDDEN, "Actor role is not permitted");
        }
    }

    private static <T extends Enum<T>> T parse(Class<T> type, String value) {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Bond decision fields are invalid");
        }
    }
}

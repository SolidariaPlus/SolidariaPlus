package com.solidariaplus.tellertreasury.vaultreconciliation.web;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.AdjustmentDirection;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.AdjustmentStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.DifferenceType;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.OpeningAuthorization;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionDifference;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.VaultAdjustment;
import com.solidariaplus.tellertreasury.vaultreconciliation.service.BoardControlService;
import com.solidariaplus.tellertreasury.vaultreconciliation.service.VaultAdjustmentService;
import java.security.Principal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

/** Dual control of differences, openings and vault adjustments. */
@Controller
public class VaultControlController {

    private static final String BOARD = "hasRole('BOARD')";

    private final BoardControlService controls;
    private final VaultAdjustmentService adjustments;

    public VaultControlController(BoardControlService controls, VaultAdjustmentService adjustments) {
        this.controls = controls;
        this.adjustments = adjustments;
    }

    /** {@code SessionDifference} of the schema. */
    public record DifferenceView(
            UUID differenceId,
            UUID sessionId,
            DifferenceType type,
            long amount,
            String justification,
            OffsetDateTime acknowledgedAt,
            String note) {

        static DifferenceView of(SessionDifference difference) {
            return new DifferenceView(
                    difference.differenceId(),
                    difference.sessionId(),
                    difference.type(),
                    difference.amountCents(),
                    difference.justification(),
                    difference.acknowledgedAt() == null
                            ? null
                            : difference.acknowledgedAt().atOffset(ZoneOffset.UTC),
                    difference.note());
        }
    }

    /** {@code OpeningAuthorization} of the schema. */
    public record AuthorizationView(
            UUID authorizationId, String tellerSub, String reason, OffsetDateTime authorizedAt) {

        static AuthorizationView of(OpeningAuthorization authorization) {
            return new AuthorizationView(
                    authorization.authorizationId(),
                    authorization.tellerSub(),
                    authorization.reason(),
                    authorization.authorizedAt().atOffset(ZoneOffset.UTC));
        }
    }

    /** {@code VaultAdjustment} of the schema. */
    public record AdjustmentView(
            UUID adjustmentId,
            AdjustmentDirection direction,
            long amount,
            String reason,
            AdjustmentStatus status,
            String requestedBySub,
            String authorizedBySub,
            LocalDate businessDate) {

        static AdjustmentView of(VaultAdjustment adjustment) {
            return new AdjustmentView(
                    adjustment.adjustmentId(),
                    adjustment.direction(),
                    adjustment.amountCents(),
                    adjustment.reason(),
                    adjustment.status(),
                    adjustment.requestedBySub(),
                    adjustment.authorizedBySub(),
                    adjustment.businessDate());
        }
    }

    @MutationMapping
    @PreAuthorize(BOARD)
    public DifferenceView acknowledgeDifference(
            @Argument UUID differenceId, @Argument String note, Principal principal) {
        return DifferenceView.of(controls.acknowledge(principal.getName(), differenceId, note));
    }

    @MutationMapping
    @PreAuthorize(BOARD)
    public AuthorizationView authorizeOpening(
            @Argument String tellerSub, @Argument String reason, Principal principal) {
        return AuthorizationView.of(controls.authorizeOpening(principal.getName(), tellerSub, reason));
    }

    @MutationMapping
    @PreAuthorize("hasRole('TELLER')")
    public AdjustmentView requestVaultAdjustment(
            @Argument AdjustmentDirection direction,
            @Argument long amount,
            @Argument String reason,
            Principal principal) {
        return AdjustmentView.of(adjustments.request(principal.getName(), direction, amount, reason));
    }

    @MutationMapping
    @PreAuthorize(BOARD)
    public AdjustmentView authorizeVaultAdjustment(@Argument UUID adjustmentId, Principal principal) {
        return AdjustmentView.of(adjustments.authorize(principal.getName(), adjustmentId));
    }

    @QueryMapping
    @PreAuthorize(BOARD)
    public List<AdjustmentView> pendingVaultAdjustments() {
        return adjustments.pending().stream().map(AdjustmentView::of).toList();
    }
}

package com.solidariaplus.membership.smartkyconboarding.application.command;

import java.util.List;
import java.util.UUID;

public record DecideBondCommand(
        UUID kycFileId, String bondType, String decision, List<String> reasonCodes, String actorSub) {
    public DecideBondCommand {
        reasonCodes = reasonCodes == null ? List.of() : List.copyOf(reasonCodes);
    }
}

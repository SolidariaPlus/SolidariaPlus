package com.solidariaplus.membership.smartkyconboarding.application.command;

import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import java.util.UUID;

public record OpenKycFileCommand(UUID memberId, ExtractionMode extractionMode, String actorSub) {}

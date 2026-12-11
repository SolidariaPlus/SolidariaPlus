package com.solidariaplus.membership.smartkyconboarding.application.dto;

import java.time.Instant;
import java.util.UUID;

public record DocumentDownloadDto(UUID documentId, String downloadUrl, Instant expiresAt) {}

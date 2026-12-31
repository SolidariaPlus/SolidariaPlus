package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public record SessionCount(
        @Enumerated(EnumType.STRING) CountPhase phase,
        @Column(name = "denomination_cents") int denominationCents,
        int quantity) {}

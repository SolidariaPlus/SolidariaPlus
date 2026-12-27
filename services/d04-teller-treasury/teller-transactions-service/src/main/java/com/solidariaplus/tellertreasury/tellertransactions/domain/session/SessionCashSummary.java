package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

/** Cents; {@code net} may be negative. */
public record SessionCashSummary(
        long received, long paidOut, long reversed, long net, int transactions, int unresolved) {}

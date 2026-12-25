package com.solidaria.savings.application;

/** Closing balance of an account together with the member that owns it. */
public record MemberClosingSnapshotView(String memberId, ClosingSnapshotView snapshot) {}

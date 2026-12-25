package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Closing balances of MS-03, page by page. */
public interface ClosingBalancePort {

    record ClosingBalance(UUID accountId, UUID memberId, MoneyCents balance) {}

    /** {@code nextPageToken} is null on the last page. */
    record Page(List<ClosingBalance> balances, String nextPageToken) {}

    /** Accounts are ordered by id; {@code pageToken} is the last one already read, or null. */
    Page page(LocalDate businessDate, String pageToken, int size);
}

package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** MS-04. */
public interface ContributionDuesPort {

    record Due(UUID dueId, String dueType, String period, LocalDate dueDate, MoneyCents outstanding) {}

    record OutstandingDues(MemberId memberId, List<Due> dues, MoneyCents totalOutstanding) {}

    OutstandingDues outstanding(MemberId memberId);
}

package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;

/** Gap-free: the number is returned if the unit of work rolls back (ADR-007). */
public interface FolioPort {

    Folio next(int financialYear);
}

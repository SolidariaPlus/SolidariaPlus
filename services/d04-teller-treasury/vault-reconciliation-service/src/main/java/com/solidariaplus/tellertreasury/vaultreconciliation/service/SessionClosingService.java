package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import com.solidariaplus.tellertreasury.vaultreconciliation.client.TellerSummaryClient;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.CashCount;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.TillSession;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Asks MS-08 for its figure before the transaction, so no lock is held while it answers. */
@Service
public class SessionClosingService {

    private final TellerSummaryClient tellerWindow;
    private final SessionCommandService commands;

    public SessionClosingService(TellerSummaryClient tellerWindow, SessionCommandService commands) {
        this.tellerWindow = tellerWindow;
        this.commands = commands;
    }

    public TillSession close(String teller, UUID sessionId, CashCount count, String justification, String tellerToken) {
        OptionalLong netCash = tellerWindow.netCash(sessionId, tellerToken);
        return commands.close(teller, sessionId, count, justification, netCash);
    }
}

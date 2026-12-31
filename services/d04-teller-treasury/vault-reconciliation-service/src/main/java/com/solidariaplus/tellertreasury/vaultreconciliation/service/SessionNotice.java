package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Live message for one teller, or for everyone with a role when {@code subject} is null. */
public record SessionNotice(String role, String subject, Map<String, Object> message) {

    static SessionNotice toTeller(String subject, String type, UUID sessionId, Map<String, Object> data) {
        return new SessionNotice("ROLE_TELLER", subject, message(type, sessionId, data));
    }

    static SessionNotice toBoard(String type, UUID sessionId, Map<String, Object> data) {
        return new SessionNotice("ROLE_BOARD", null, message(type, sessionId, data));
    }

    private static Map<String, Object> message(String type, UUID sessionId, Map<String, Object> data) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("type", type);
        message.put("sessionId", sessionId.toString());
        message.putAll(data);
        return message;
    }
}

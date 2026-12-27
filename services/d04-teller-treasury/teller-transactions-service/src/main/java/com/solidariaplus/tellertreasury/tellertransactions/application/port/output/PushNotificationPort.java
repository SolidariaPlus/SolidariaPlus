package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import java.util.Set;
import java.util.UUID;

/** WebSocket push to tellers and the Board. */
public interface PushNotificationPort {

    record Notification(String type, UUID subjectId, Set<String> roles, Set<Subject> recipients) {}

    void send(Notification notification);
}

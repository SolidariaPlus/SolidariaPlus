package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import com.solidariaplus.membership.smartkyconboarding.domain.event.BondCertified;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondRejected;
import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycDocumentAccessed;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileOpened;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Structured CloudEvents 1.0 serializer following contracts/asyncapi/smart-kyc-onboarding.asyncapi.yaml. KYC events
 * deliberately carry no extracted PII.
 */
final class CloudEventJson {
    private static final String SOURCE = "/services/smart-kyc-onboarding-service";

    private CloudEventJson() {}

    static String serialize(DomainEvent event) {
        Map<String, String> data = new LinkedHashMap<>();
        String name;
        String subject;
        String domain = "membership";
        if (event instanceof KycFileOpened opened) {
            name = "KycFileOpened";
            subject = opened.kycFileId().toString();
            data.put("kycFileId", subject);
            data.put("memberId", opened.memberId().toString());
            data.put("openedAt", event.occurredAt().toString());
        } else if (event instanceof KycFileReady ready) {
            name = "KycFileReady";
            subject = ready.kycFileId().toString();
            data.put("kycFileId", subject);
            data.put("memberId", ready.memberId().toString());
            data.put("extractionMode", ready.extractionMode().name());
            data.put("readyAt", event.occurredAt().toString());
            data.put("audience", ready.audience().name());
        } else if (event instanceof BondCertified certified) {
            name = "BondCertified";
            subject = certified.memberId().toString();
            data.put("memberId", subject);
            data.put("kycFileId", certified.kycFileId().toString());
            data.put("bondType", certified.bondType().name());
            data.put("decidedAt", event.occurredAt().toString());
        } else if (event instanceof BondRejected rejected) {
            name = "BondRejected";
            subject = rejected.memberId().toString();
            data.put("memberId", subject);
            data.put("kycFileId", rejected.kycFileId().toString());
            data.put("reasonCode", rejected.reasonCode().name());
            data.put("decidedAt", event.occurredAt().toString());
        } else if (event instanceof KycDocumentAccessed accessed) {
            // Document accesses travel on audit.records as AuditRecord events.
            name = "AuditRecord";
            domain = "compliance";
            subject = accessed.auditRecord().entityId().toString();
            data.putAll(auditData(accessed.auditRecord()));
        } else {
            throw new IllegalArgumentException(
                    "Unsupported KYC domain event: " + event.getClass().getName());
        }
        return envelope(
                event.eventId().toString(),
                domain,
                name,
                subject,
                event.occurredAt().toString(),
                mapJson(data));
    }

    static String serializeAudit(AuditRecord audit) {
        return mapJson(auditData(audit));
    }

    private static Map<String, String> auditData(AuditRecord audit) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("recordId", audit.recordId().toString());
        values.put("recordType", audit.recordType());
        values.put("action", audit.action());
        values.put("actorSub", audit.actorSub());
        values.put("actorRole", audit.actorRole().name());
        values.put("entityType", audit.entityType());
        values.put("entityId", audit.entityId().toString());
        values.put("outcome", audit.outcome());
        values.put("occurredAt", audit.occurredAt().toString());
        return values;
    }

    private static String envelope(
            String id, String domain, String name, String subject, String timestamp, String data) {
        return "{\"specversion\":\"1.0\",\"id\":\"" + escape(id)
                + "\",\"source\":\"" + SOURCE
                + "\",\"type\":\"ec.solidariaplus." + domain + "." + escape(name)
                + ".v1\",\"subject\":\"" + escape(subject)
                + "\",\"time\":\"" + escape(timestamp)
                + "\",\"datacontenttype\":\"application/json\",\"dataschema\":\"urn:solidariaplus:schema:"
                + domain + ":" + escape(name)
                + ":v1\",\"correlationid\":\"" + escape(id)
                + "\",\"data\":" + data + "}";
    }

    private static String mapJson(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(entry -> "\"" + escape(entry.getKey()) + "\":\"" + escape(entry.getValue()) + "\"")
                .collect(Collectors.joining(",", "{", "}"));
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}

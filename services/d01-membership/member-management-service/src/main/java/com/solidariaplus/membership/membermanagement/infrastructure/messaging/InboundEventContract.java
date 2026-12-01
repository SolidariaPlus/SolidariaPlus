package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

/**
 * The consumed messages of contracts/asyncapi/member-management.asyncapi.yaml: producer, required
 * fields and their types. Additional fields are allowed (additive evolution).
 */
final class InboundEventContract {
    private static final String KYC = "/services/smart-kyc-onboarding-service";
    private static final String DEPOSITS = "/services/interest-and-contributions-service";
    private static final String LOANS = "/services/portfolio-recovery-service";

    private static final Set<String> BOND_TYPES = Set.of(
            "SAME_GUILD_OR_INSTITUTION",
            "COMMON_EMPLOYER",
            "FAMILY_GROUP",
            "NEIGHBOURHOOD",
            "OTHER_COOPERATIVE_MEMBERSHIP");
    private static final Set<String> REASON_CODES =
            Set.of("EVIDENCE_MISSING", "EVIDENCE_INCONSISTENT", "BOND_TYPE_NOT_MET", "DOCUMENT_INVALID", "OTHER");

    enum Type {
        BOND_CERTIFIED("ec.solidariaplus.membership.BondCertified"),
        BOND_REJECTED("ec.solidariaplus.membership.BondRejected"),
        MEMBER_IN_ARREARS("ec.solidariaplus.deposits.MemberInArrears"),
        ARREARS_CLEARED("ec.solidariaplus.deposits.ArrearsCleared"),
        MEMBER_DELINQUENT("ec.solidariaplus.loans.MemberDelinquent"),
        DELINQUENCY_CLEARED("ec.solidariaplus.loans.DelinquencyCleared");

        private final String name;

        Type(String name) {
            this.name = name;
        }
    }

    private static final Map<String, Type> BY_NAME =
            Arrays.stream(Type.values()).collect(Collectors.toMap(type -> type.name, type -> type));

    private InboundEventContract() {}

    /**
     * The type of a record that MS-01 consumes, or {@code null} for the other events of these topics.
     * A consumed event of another major version, or one that breaks its schema, is rejected.
     */
    static Type validate(IncomingCloudEvent event) {
        if (event == null || event.type() == null) {
            throw new InvalidEventException("Missing attribute: type");
        }
        int version = event.type().lastIndexOf(".v");
        Type type = version < 0 ? null : BY_NAME.get(event.type().substring(0, version));
        if (type == null) {
            return null;
        }
        require("v1".equals(event.type().substring(version + 1)), "Unsupported major version of " + type);
        require("1.0".equals(event.specversion()), "Invalid attribute: specversion");
        require(event.id() != null, "Missing attribute: id");
        require(source(type).equals(event.source()), "Invalid attribute: source");
        require(event.data() != null && event.data().isObject(), "Missing attribute: data");
        fields(type)
                .forEach((field, rule) -> require(rule.test(event.data().path(field)), "Invalid field: data." + field));
        return type;
    }

    private static String source(Type type) {
        return switch (type) {
            case BOND_CERTIFIED, BOND_REJECTED -> KYC;
            case MEMBER_IN_ARREARS, ARREARS_CLEARED -> DEPOSITS;
            case MEMBER_DELINQUENT, DELINQUENCY_CLEARED -> LOANS;
        };
    }

    /** The {@code required} list of each data schema. */
    private static Map<String, Predicate<JsonNode>> fields(Type type) {
        Predicate<JsonNode> id = node -> parses(node, UUID::fromString);
        Predicate<JsonNode> instant = node -> parses(node, Instant::parse);
        Predicate<JsonNode> date = node -> parses(node, LocalDate::parse);
        Predicate<JsonNode> positive = node -> node.isIntegralNumber() && node.asLong() >= 1;
        return switch (type) {
            case BOND_CERTIFIED ->
                Map.of("memberId", id, "kycFileId", id, "bondType", oneOf(BOND_TYPES), "decidedAt", instant);
            case BOND_REJECTED ->
                Map.of("memberId", id, "kycFileId", id, "reasonCode", oneOf(REASON_CODES), "decidedAt", instant);
            case MEMBER_IN_ARREARS ->
                Map.of("memberId", id, "arrearsCents", positive, "sinceDate", date, "detectedAt", instant);
            case ARREARS_CLEARED -> Map.of("memberId", id, "clearedAt", instant);
            case MEMBER_DELINQUENT ->
                Map.of("memberId", id, "loanId", id, "daysPastDue", positive, "detectedAt", instant);
            case DELINQUENCY_CLEARED -> Map.of("memberId", id, "loanId", id, "clearedAt", instant);
        };
    }

    private static void require(boolean condition, String reason) {
        if (!condition) {
            throw new InvalidEventException(reason);
        }
    }

    private static Predicate<JsonNode> oneOf(Set<String> values) {
        return node -> node.isString() && values.contains(node.asString());
    }

    private static boolean parses(JsonNode node, Function<String, ?> parser) {
        if (!node.isString()) {
            return false;
        }
        try {
            parser.apply(node.asString());
            return true;
        } catch (IllegalArgumentException | DateTimeParseException e) {
            return false;
        }
    }
}

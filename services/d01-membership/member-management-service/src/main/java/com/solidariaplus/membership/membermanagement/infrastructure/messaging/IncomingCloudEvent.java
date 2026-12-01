package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** The CloudEvent attributes that consumers read; unknown fields are ignored. */
record IncomingCloudEvent(String specversion, UUID id, String source, String type, UUID correlationid, JsonNode data) {}

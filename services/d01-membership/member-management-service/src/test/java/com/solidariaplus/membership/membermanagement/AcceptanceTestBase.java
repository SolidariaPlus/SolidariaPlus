package com.solidariaplus.membership.membermanagement;

import static org.awaitility.Awaitility.await;

import com.solidariaplus.membership.membermanagement.application.service.MemberLifecycleService;
import com.solidariaplus.membership.membermanagement.application.service.MembershipSignalService;
import com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

/** Synthetic members and probes shared by the acceptance tests. */
abstract class AcceptanceTestBase extends IntegrationTestBase {
    static final Duration PATIENCE = Duration.ofSeconds(60);

    @Autowired
    RegisterCandidateService registration;

    @Autowired
    MemberLifecycleService lifecycle;

    @Autowired
    MembershipSignalService signals;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper mapper;

    static String identityNumber() {
        return String.valueOf(ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L));
    }

    static int certificateNumber() {
        return ThreadLocalRandom.current().nextInt(2_000_000, 3_000_000);
    }

    Member candidate() {
        return registration.register(new RegisterCandidateService.Command(
                "Synthetic Person",
                identityNumber(),
                "0990000000",
                "synthetic@example.ec",
                "Street 1",
                BondType.FAMILY_GROUP));
    }

    UUID activeMember() {
        UUID memberId = candidate().memberId();
        signals.bondCertified(Uuids.v7(), memberId);
        lifecycle.admit(memberId, certificateNumber(), LocalDate.of(2026, 1, 2));
        return memberId;
    }

    String status(UUID memberId) {
        return jdbc.sql("SELECT status FROM members WHERE member_id = ?")
                .param(memberId)
                .query(String.class)
                .single();
    }

    long unpublished(UUID memberId) {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE event_key = ? AND published_at IS NULL")
                .param(memberId.toString())
                .query(Long.class)
                .single();
    }

    /** Records of a topic, from the beginning, until the condition holds. */
    static List<ConsumerRecord<String, String>> consume(
            String topic, java.util.function.Predicate<List<ConsumerRecord<String, String>>> complete) {
        Map<String, Object> settings = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "probe-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest");
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer =
                new KafkaConsumer<>(settings, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            await().atMost(PATIENCE).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
                return complete.test(records);
            });
        }
        return records;
    }
}

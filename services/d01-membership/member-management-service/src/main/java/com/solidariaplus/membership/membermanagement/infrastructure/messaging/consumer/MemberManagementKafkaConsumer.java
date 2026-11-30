package com.solidariaplus.membership.membermanagement.infrastructure.messaging.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.solidariaplus.membership.membermanagement.application.event.handler.ArrearsClearedHandler;
import com.solidariaplus.membership.membermanagement.application.event.handler.BondCertifiedHandler;
import com.solidariaplus.membership.membermanagement.application.event.handler.BondRejectedHandler;
import com.solidariaplus.membership.membermanagement.application.event.handler.DelinquencyClearedHandler;
import com.solidariaplus.membership.membermanagement.application.event.handler.MemberDelinquentHandler;
import com.solidariaplus.membership.membermanagement.application.event.handler.MemberInArrearsHandler;
import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.event.ArrearsCleared;
import com.solidariaplus.membership.membermanagement.domain.event.BondCertified;
import com.solidariaplus.membership.membermanagement.domain.event.BondRejected;
import com.solidariaplus.membership.membermanagement.domain.event.DelinquencyCleared;
import com.solidariaplus.membership.membermanagement.domain.event.MemberDelinquent;
import com.solidariaplus.membership.membermanagement.domain.event.MemberInArrears;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MemberManagementKafkaConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(MemberManagementKafkaConsumer.class);

    private final ObjectMapper objectMapper;
    private final BondCertifiedHandler bondCertifiedHandler;
    private final BondRejectedHandler bondRejectedHandler;
    private final MemberInArrearsHandler memberInArrearsHandler;
    private final ArrearsClearedHandler arrearsClearedHandler;
    private final MemberDelinquentHandler memberDelinquentHandler;
    private final DelinquencyClearedHandler delinquencyClearedHandler;
    private final MemberManagementMetrics metrics;

    public MemberManagementKafkaConsumer(
            ObjectMapper objectMapper,
            BondCertifiedHandler bondCertifiedHandler,
            BondRejectedHandler bondRejectedHandler,
            MemberInArrearsHandler memberInArrearsHandler,
            ArrearsClearedHandler arrearsClearedHandler,
            MemberDelinquentHandler memberDelinquentHandler,
            DelinquencyClearedHandler delinquencyClearedHandler,
            MemberManagementMetrics metrics) {
        this.objectMapper = objectMapper;
        this.bondCertifiedHandler = bondCertifiedHandler;
        this.bondRejectedHandler = bondRejectedHandler;
        this.memberInArrearsHandler = memberInArrearsHandler;
        this.arrearsClearedHandler = arrearsClearedHandler;
        this.memberDelinquentHandler = memberDelinquentHandler;
        this.delinquencyClearedHandler = delinquencyClearedHandler;
        this.metrics = metrics;
    }

    @KafkaListener(
            topics = "smart-kyc-onboarding.events",
            groupId = "member-management-service",
            containerFactory = "kafkaListenerContainerFactory")
    public void consumeSmartKycEvents(ConsumerRecord<String, String> record) {
        try {
            CloudEventWrapper wrapper = objectMapper.readValue(record.value(), CloudEventWrapper.class);

            switch (wrapper.type()) {
                case "ec.solidariaplus.membership.BondCertified.v1" -> {
                    BondCertified event = objectMapper.readValue(wrapper.data(), BondCertified.class);
                    bondCertifiedHandler.handle(event);
                }
                case "ec.solidariaplus.membership.BondRejected.v1" -> {
                    BondRejected event = objectMapper.readValue(wrapper.data(), BondRejected.class);
                    bondRejectedHandler.handle(event);
                }
                default -> throw new IllegalArgumentException("Unsupported smart-kyc-onboarding event type");
            }
            metrics.recordConsumerResult("smart-kyc-onboarding.events", "success");
        } catch (Exception e) {
            metrics.recordConsumerResult("smart-kyc-onboarding.events", "failure");
            LOG.error(
                    "Kafka record processing failed (topic={}, partition={}, offset={}, error_type={})",
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    e.getClass().getSimpleName());
            throw new IllegalStateException("Unable to process Kafka record at " + record.topic() + "-"
                    + record.partition() + "@" + record.offset());
        }
    }

    @KafkaListener(
            topics = "interest-and-contributions.events",
            groupId = "member-management-service",
            containerFactory = "kafkaListenerContainerFactory")
    public void consumeInterestAndContributionsEvents(ConsumerRecord<String, String> record) {
        try {
            CloudEventWrapper wrapper = objectMapper.readValue(record.value(), CloudEventWrapper.class);

            switch (wrapper.type()) {
                case "ec.solidariaplus.deposits.MemberInArrears.v1" -> {
                    MemberInArrears event = objectMapper.readValue(wrapper.data(), MemberInArrears.class);
                    memberInArrearsHandler.handle(event);
                }
                case "ec.solidariaplus.deposits.ArrearsCleared.v1" -> {
                    ArrearsCleared event = objectMapper.readValue(wrapper.data(), ArrearsCleared.class);
                    arrearsClearedHandler.handle(event);
                }
                default -> throw new IllegalArgumentException("Unsupported interest-and-contributions event type");
            }
            metrics.recordConsumerResult("interest-and-contributions.events", "success");
        } catch (Exception e) {
            metrics.recordConsumerResult("interest-and-contributions.events", "failure");
            LOG.error(
                    "Kafka record processing failed (topic={}, partition={}, offset={}, error_type={})",
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    e.getClass().getSimpleName());
            throw new IllegalStateException("Unable to process Kafka record at " + record.topic() + "-"
                    + record.partition() + "@" + record.offset());
        }
    }

    @KafkaListener(
            topics = "portfolio-recovery.events",
            groupId = "member-management-service",
            containerFactory = "kafkaListenerContainerFactory")
    public void consumePortfolioRecoveryEvents(ConsumerRecord<String, String> record) {
        try {
            CloudEventWrapper wrapper = objectMapper.readValue(record.value(), CloudEventWrapper.class);

            switch (wrapper.type()) {
                case "ec.solidariaplus.loans.MemberDelinquent.v1" -> {
                    MemberDelinquent event = objectMapper.readValue(wrapper.data(), MemberDelinquent.class);
                    memberDelinquentHandler.handle(event);
                }
                case "ec.solidariaplus.loans.DelinquencyCleared.v1" -> {
                    DelinquencyCleared event = objectMapper.readValue(wrapper.data(), DelinquencyCleared.class);
                    delinquencyClearedHandler.handle(event);
                }
                default -> throw new IllegalArgumentException("Unsupported portfolio-recovery event type");
            }
            metrics.recordConsumerResult("portfolio-recovery.events", "success");
        } catch (Exception e) {
            metrics.recordConsumerResult("portfolio-recovery.events", "failure");
            LOG.error(
                    "Kafka record processing failed (topic={}, partition={}, offset={}, error_type={})",
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    e.getClass().getSimpleName());
            throw new IllegalStateException("Unable to process Kafka record at " + record.topic() + "-"
                    + record.partition() + "@" + record.offset());
        }
    }

    public record CloudEventWrapper(
            String id,
            String source,
            String type,
            String subject,
            String time,
            String datacontenttype,
            String dataschema,
            String correlationid,
            String causationid,
            String traceparent,
            String data) {}
}

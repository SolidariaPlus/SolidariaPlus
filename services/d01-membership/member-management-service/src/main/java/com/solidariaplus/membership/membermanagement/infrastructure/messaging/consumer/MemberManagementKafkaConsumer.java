package com.solidariaplus.membership.membermanagement.infrastructure.messaging.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.solidariaplus.membership.membermanagement.application.event.handler.*;
import com.solidariaplus.membership.membermanagement.domain.event.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MemberManagementKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(MemberManagementKafkaConsumer.class);

    private final ObjectMapper objectMapper;
    private final BondCertifiedHandler bondCertifiedHandler;
    private final BondRejectedHandler bondRejectedHandler;
    private final MemberInArrearsHandler memberInArrearsHandler;
    private final ArrearsClearedHandler arrearsClearedHandler;
    private final MemberDelinquentHandler memberDelinquentHandler;
    private final DelinquencyClearedHandler delinquencyClearedHandler;

    public MemberManagementKafkaConsumer(
            ObjectMapper objectMapper,
            BondCertifiedHandler bondCertifiedHandler,
            BondRejectedHandler bondRejectedHandler,
            MemberInArrearsHandler memberInArrearsHandler,
            ArrearsClearedHandler arrearsClearedHandler,
            MemberDelinquentHandler memberDelinquentHandler,
            DelinquencyClearedHandler delinquencyClearedHandler) {
        this.objectMapper = objectMapper;
        this.bondCertifiedHandler = bondCertifiedHandler;
        this.bondRejectedHandler = bondRejectedHandler;
        this.memberInArrearsHandler = memberInArrearsHandler;
        this.arrearsClearedHandler = arrearsClearedHandler;
        this.memberDelinquentHandler = memberDelinquentHandler;
        this.delinquencyClearedHandler = delinquencyClearedHandler;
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
            }
        } catch (Exception e) {
            log.error("Failed to process smart-kyc-onboarding event: {}", e.getMessage(), e);
            throw new RuntimeException(e);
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
            }
        } catch (Exception e) {
            log.error("Failed to process interest-and-contributions event: {}", e.getMessage(), e);
            throw new RuntimeException(e);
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
            }
        } catch (Exception e) {
            log.error("Failed to process portfolio-recovery event: {}", e.getMessage(), e);
            throw new RuntimeException(e);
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

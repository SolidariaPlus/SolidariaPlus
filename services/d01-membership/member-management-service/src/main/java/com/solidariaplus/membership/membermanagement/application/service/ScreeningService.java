package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.error.InvalidRestrictedListException;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedEntry;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListStatus;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningList;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningSubject;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListParser;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ScreeningRepository;
import com.solidariaplus.membership.membermanagement.domain.service.ScreeningPolicy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Background screening (ADR-081): every uploaded list against all candidates and members, and every
 * admitted member against the lists in force. Failures leave the work pending and are retried;
 * repeating it is harmless because a match is stored once. Logs carry identifiers only.
 */
@Service
public class ScreeningService {
    private static final Logger LOG = LoggerFactory.getLogger(ScreeningService.class);
    private static final int BATCH = 200;
    // The upload URL has expired by then and a late upload has finished.
    private static final Duration UPLOAD_GRACE = Duration.ofMinutes(1);

    private final RestrictedListsRepository lists;
    private final ScreeningRepository screening;
    private final RestrictedListStoragePort storage;
    private final RestrictedListParser parser;
    private final ScreeningMatchRecorder recorder;
    private final EncryptionService encryption;
    private final MemberManagementMetrics metrics;
    private final Clock clock;
    private final double nameThreshold;

    public ScreeningService(
            RestrictedListsRepository lists,
            ScreeningRepository screening,
            RestrictedListStoragePort storage,
            RestrictedListParser parser,
            ScreeningMatchRecorder recorder,
            EncryptionService encryption,
            MemberManagementMetrics metrics,
            Clock clock,
            @Value("${app.screening.name-threshold}") double nameThreshold) {
        this.lists = lists;
        this.screening = screening;
        this.storage = storage;
        this.parser = parser;
        this.recorder = recorder;
        this.encryption = encryption;
        this.metrics = metrics;
        this.clock = clock;
        this.nameThreshold = nameThreshold;
    }

    private record Loaded(UUID listId, List<RestrictedEntry> entries) {}

    @Scheduled(fixedDelayString = "${app.screening.poll-interval}")
    public void screenUploadedLists() {
        // SCREENING lists are the ones a previous run did not finish.
        for (ScreeningList list :
                lists.findByStatus(RestrictedListStatus.PENDING_UPLOAD, RestrictedListStatus.SCREENING)) {
            try {
                screen(list);
            } catch (InvalidRestrictedListException e) {
                lists.updateStatus(list.listId(), RestrictedListStatus.REJECTED, e.reason(), 0);
                metrics.recordScreeningFailure("invalid_list");
                LOG.warn("Restricted list rejected (list_id={}, reason={})", list.listId(), e.reason());
            } catch (RuntimeException e) {
                failed("list", list.listId(), e);
            }
        }
    }

    private void screen(ScreeningList list) {
        Optional<byte[]> content = storage.read(list.s3Key());
        if (content.isEmpty()) {
            if (clock.instant().isAfter(list.uploadExpiresAt().plus(UPLOAD_GRACE))) {
                lists.updateStatus(list.listId(), RestrictedListStatus.EXPIRED, null, 0);
            }
            return;
        }
        List<RestrictedEntry> entries = parser.parse(content.get());
        // In force before the members are read, so a member admitted meanwhile is screened too.
        lists.updateStatus(list.listId(), RestrictedListStatus.SCREENING, null, entries.size());
        Loaded loaded = new Loaded(list.listId(), entries);
        UUID runId = Uuids.v7();
        UUID after = null;
        List<ScreeningSubject> page = screening.subjectsAfter(after, BATCH);
        int unreadable = 0;
        while (!page.isEmpty()) {
            for (ScreeningSubject subject : page) {
                unreadable += screened(subject, List.of(loaded), runId) ? 0 : 1;
            }
            after = page.getLast().memberId();
            page = screening.subjectsAfter(after, BATCH);
        }
        if (unreadable > 0) {
            // The others have been reported; the list stays pending until every member is screened.
            throw new IllegalStateException(unreadable + " members could not be screened");
        }
        lists.updateStatus(list.listId(), RestrictedListStatus.SCREENED, null, entries.size());
        LOG.info("Restricted list screened (list_id={}, entries={})", list.listId(), entries.size());
    }

    @Scheduled(fixedDelayString = "${app.screening.poll-interval}")
    public void screenAdmittedMembers() {
        List<ScreeningSubject> admitted = screening.admittedNotScreened(BATCH);
        if (admitted.isEmpty()) {
            return;
        }
        try {
            List<Loaded> inForce = listsInForce();
            UUID runId = Uuids.v7();
            for (ScreeningSubject subject : admitted) {
                if (screened(subject, inForce, runId)) {
                    screening.markScreened(subject.memberId(), clock.instant());
                }
            }
        } catch (RuntimeException e) {
            failed("admission", null, e);
        }
    }

    private List<Loaded> listsInForce() {
        List<Loaded> loaded = new ArrayList<>();
        for (ScreeningList list : lists.findByStatus(RestrictedListStatus.SCREENING, RestrictedListStatus.SCREENED)) {
            byte[] content = storage.read(list.s3Key())
                    .orElseThrow(() -> new IllegalStateException("A screened list is missing"));
            loaded.add(new Loaded(list.listId(), parser.parse(content)));
        }
        return loaded;
    }

    /** A member that fails does not hold back the others. */
    private boolean screened(ScreeningSubject subject, List<Loaded> against, UUID runId) {
        try {
            against.forEach(list -> compare(subject, list, runId));
            return true;
        } catch (RuntimeException e) {
            metrics.recordScreeningFailure("member");
            LOG.error(
                    "Member could not be screened (member_id={}, error_type={})",
                    subject.memberId(),
                    e.getClass().getSimpleName());
            return false;
        }
    }

    private void compare(ScreeningSubject subject, Loaded list, UUID runId) {
        String identityNumber = encryption.decrypt(subject.identityNumberEnc());
        String fullName = encryption.decrypt(subject.fullNameEnc());
        Instant now = clock.instant();
        for (RestrictedEntry entry : list.entries()) {
            ScreeningPolicy.match(entry, identityNumber, fullName, nameThreshold)
                    .ifPresent(hit -> recorder.record(subject.memberId(), list.listId(), runId, hit, now));
        }
    }

    private void failed(String stage, UUID listId, RuntimeException e) {
        metrics.recordScreeningFailure(stage);
        LOG.error(
                "Screening failed, it will be retried (stage={}, list_id={}, error_type={})",
                stage,
                listId,
                e.getClass().getSimpleName());
    }
}

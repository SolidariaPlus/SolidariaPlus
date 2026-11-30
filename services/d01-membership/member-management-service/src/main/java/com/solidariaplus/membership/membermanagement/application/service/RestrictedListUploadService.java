package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.error.ValidationException;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListUploadRequest;
import com.solidariaplus.membership.membermanagement.domain.port.in.RequestRestrictedListUploadUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RestrictedListUploadService implements RequestRestrictedListUploadUseCase {

    private static final Logger LOG = LoggerFactory.getLogger(RestrictedListUploadService.class);
    private final RestrictedListsRepository restrictedListsRepository;
    private final RestrictedListStoragePort storagePort;
    private final EventPublisherPort eventPublisher;
    private final MemberManagementMetrics metrics;

    public RestrictedListUploadService(
            RestrictedListsRepository restrictedListsRepository,
            RestrictedListStoragePort storagePort,
            EventPublisherPort eventPublisher,
            MemberManagementMetrics metrics) {
        this.restrictedListsRepository = restrictedListsRepository;
        this.storagePort = storagePort;
        this.eventPublisher = eventPublisher;
        this.metrics = metrics;
    }

    @Override
    public RestrictedListUploadRequest requestRestrictedListUpload(
            String filename, String contentType, UUID uploadedBySub) {
        if (filename == null || filename.trim().isEmpty()) {
            throw new ValidationException("Filename is required");
        }
        if (contentType == null || !contentType.equals("text/csv")) {
            throw new ValidationException("Content type must be text/csv");
        }

        UUID listId = UUID.randomUUID();
        String s3Key = "restricted-lists/" + listId + ".csv";
        Instant expiresAt = Instant.now().plusSeconds(300); // 5 minutes

        String presignedUrl;
        try {
            presignedUrl = storagePort.generatePresignedUploadUrl(filename, contentType, listId, expiresAt);
        } catch (RuntimeException e) {
            metrics.recordDependencyFailure("s3", "presign_restricted_list_upload");
            LOG.error(
                    "S3 presigned URL generation failed (error_type={})",
                    e.getClass().getSimpleName());
            throw new IllegalStateException("Restricted-list upload is temporarily unavailable");
        }

        RestrictedList restrictedList = new RestrictedList(
                listId, filename, "Uploaded by compliance delegate", s3Key, Instant.now(), uploadedBySub);
        restrictedListsRepository.save(restrictedList);

        return new RestrictedListUploadRequest(presignedUrl, listId, expiresAt);
    }
}

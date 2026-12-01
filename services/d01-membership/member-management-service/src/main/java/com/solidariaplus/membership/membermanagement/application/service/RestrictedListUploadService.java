package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListUploadRequest;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issues the upload URL of a restricted list to the Compliance delegate (ADR-081). */
@Service
@Transactional
public class RestrictedListUploadService {
    private static final Logger LOG = LoggerFactory.getLogger(RestrictedListUploadService.class);
    private static final Duration UPLOAD_VALIDITY = Duration.ofMinutes(5);

    private final RestrictedListsRepository restrictedLists;
    private final RestrictedListStoragePort storage;
    private final MemberManagementMetrics metrics;
    private final AuditTrail audit;
    private final Clock clock;

    public RestrictedListUploadService(
            RestrictedListsRepository restrictedLists,
            RestrictedListStoragePort storage,
            MemberManagementMetrics metrics,
            AuditTrail audit,
            Clock clock) {
        this.restrictedLists = restrictedLists;
        this.storage = storage;
        this.metrics = metrics;
        this.audit = audit;
        this.clock = clock;
    }

    public RestrictedListUploadRequest request(String filename, String contentType, UUID uploadedBySub) {
        if (filename == null || filename.isBlank() || filename.length() > 255 || !"text/csv".equals(contentType)) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
        UUID listId = Uuids.v7();
        String key = "restricted-lists/" + listId + ".csv";
        Instant now = clock.instant();
        String url;
        try {
            url = storage.presignUpload(key, contentType, UPLOAD_VALIDITY);
        } catch (RuntimeException e) {
            metrics.recordDependencyFailure("s3", "presign_restricted_list_upload");
            LOG.error(
                    "S3 presigned URL generation failed (error_type={})",
                    e.getClass().getSimpleName());
            throw new DomainException(ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        restrictedLists.save(new RestrictedList(
                listId,
                filename,
                "Uploaded by compliance delegate",
                key,
                now,
                now.plus(UPLOAD_VALIDITY),
                uploadedBySub));
        audit.restrictedList("RESTRICTED_LIST_UPLOADED", listId);
        return new RestrictedListUploadRequest(url, listId, now.plus(UPLOAD_VALIDITY));
    }
}

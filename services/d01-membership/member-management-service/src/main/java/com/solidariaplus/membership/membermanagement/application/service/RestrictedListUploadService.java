package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.ValidationException;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListUploadRequest;
import com.solidariaplus.membership.membermanagement.domain.port.in.RequestRestrictedListUploadUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.out.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.out.RestrictedListStoragePort;
import com.solidariaplus.membership.membermanagement.domain.port.out.RestrictedListsRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RestrictedListUploadService implements RequestRestrictedListUploadUseCase {

    private final RestrictedListsRepository restrictedListsRepository;
    private final RestrictedListStoragePort storagePort;
    private final EventPublisherPort eventPublisher;

    public RestrictedListUploadService(
            RestrictedListsRepository restrictedListsRepository,
            RestrictedListStoragePort storagePort,
            EventPublisherPort eventPublisher) {
        this.restrictedListsRepository = restrictedListsRepository;
        this.storagePort = storagePort;
        this.eventPublisher = eventPublisher;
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

        String presignedUrl = storagePort.generatePresignedUploadUrl(filename, contentType, listId, expiresAt);

        RestrictedList restrictedList = new RestrictedList(
                listId, filename, "Uploaded by compliance delegate", s3Key, Instant.now(), uploadedBySub);
        restrictedListsRepository.save(restrictedList);

        return new RestrictedListUploadRequest(presignedUrl, listId, expiresAt);
    }
}

package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondOpinion;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondProposal;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondReasonCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ConfirmedIdentity;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentMismatch;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentSlot;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFileStatus;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.EncryptionService;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption.FieldEncryptionAdapter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class KycFileItemMapper {
    static final String FILE_ENTITY = "KycFile";
    static final String DOCUMENT_ENTITY = "Document";
    static final String IDENTITY_ENTITY = "ConfirmedIdentity";
    static final String OPINION_ENTITY = "BondOpinion";
    static final String ACCESS_ENTITY = "AccessRecord";
    static final String OUTBOX_ENTITY = "Outbox";

    private final EncryptionService encryption;
    private final FieldEncryptionAdapter fieldEncryption;

    KycFileItemMapper(EncryptionService encryption, FieldEncryptionAdapter fieldEncryption) {
        this.encryption = encryption;
        this.fieldEncryption = fieldEncryption;
    }

    List<KycFileEntity> fileItems(KycFile file) {
        List<KycFileEntity> rows = new ArrayList<>();
        rows.add(fileMeta(file));
        file.documentSlots().stream()
                .map(slot -> document(file, slot.document()))
                .forEach(rows::add);
        if (file.confirmedIdentity() != null) {
            rows.add(identity(file, file.confirmedIdentity()));
        }
        if (file.bondOpinion() != null) {
            rows.add(opinion(file, file.bondOpinion()));
        }
        return rows;
    }

    KycFileEntity fileMeta(KycFile file) {
        KycFileEntity row = base("FILE#" + file.fileId(), "META", FILE_ENTITY);
        row.setFileId(file.fileId().toString());
        row.setMemberId(file.memberId().toString());
        row.setStatus(file.status().name());
        row.setExtractionMode(file.extractionMode().name());
        row.setOpenedBySub(file.openedBySub());
        row.setOpenedAt(file.openedAt().toString());
        row.setUpdatedAt(file.updatedAt().toString());
        row.setVersion(file.version());
        row.setGsi1pk("MEMBER#" + file.memberId());
        row.setGsi1sk("FILE#" + file.openedAt());
        // Sparse GSI2: open files by status; the keys are removed once the file is CERTIFIED or REJECTED.
        if (!file.status().isFinal()) {
            row.setGsi2pk("STATUS#" + file.status());
            row.setGsi2sk(file.updatedAt().toString());
        }
        return row;
    }

    KycFileEntity document(KycFile file, Document document) {
        KycFileEntity row = base("FILE#" + file.fileId(), "DOC#" + document.documentId(), DOCUMENT_ENTITY);
        row.setFileId(file.fileId().toString());
        row.setDocumentId(document.documentId().toString());
        row.setDocType(document.docType().name());
        row.setStatus(document.status().name());
        row.setS3Key(document.s3Key());
        row.setS3VersionId(document.s3VersionId());
        row.setSha256(document.sha256());
        row.setUploadUrlExpiresAt(string(document.uploadUrlExpiresAt()));
        if (document.extractedFields() != null) {
            row.setExtractedEnc(encryption.encrypt(file, encodeExtractedFields(document.extractedFields())));
        }
        row.setMismatches(
                document.mismatches().stream().map(Enum::name).sorted().toList());
        row.setFaceSimilarity(document.faceSimilarity());
        row.setReaders(document.readers().stream().sorted().toList());
        row.setAttempts(document.attempts());
        row.setProcessedAt(string(document.processedAt()));
        row.setRetentionExpiresAt(
                FieldEncryptionAdapter.retentionExpiresAt(file.updatedAt()).toString());
        row.setGsi1pk("DOCUMENT#" + document.documentId());
        row.setGsi1sk("DOC#" + document.documentId());
        return row;
    }

    KycFileEntity identity(KycFile file, ConfirmedIdentity identity) {
        KycFileEntity row = base("FILE#" + file.fileId(), "IDENTITY", IDENTITY_ENTITY);
        row.setFileId(file.fileId().toString());
        row.setNamesEnc(encryption.encrypt(file, identity.names().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        row.setIdNumberEnc(
                encryption.encrypt(file, identity.idNumber().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        row.setBirthDateEnc(encryption.encrypt(
                file, identity.birthDate().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        row.setExpiryDateEnc(encryption.encrypt(
                file, identity.expiryDate().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        row.setIdNumberBlindIndex(fieldEncryption.blindIndex(identity.idNumber()));
        row.setCheckDigitValid(identity.checkDigitValid());
        row.setConfirmedBySub(identity.confirmedBySub());
        row.setConfirmedAt(identity.confirmedAt().toString());
        row.setRetentionExpiresAt(
                FieldEncryptionAdapter.retentionExpiresAt(file.updatedAt()).toString());
        return row;
    }

    KycFileEntity opinion(KycFile file, BondOpinion opinion) {
        KycFileEntity row = base("FILE#" + file.fileId(), "OPINION", OPINION_ENTITY);
        row.setFileId(file.fileId().toString());
        row.setProposalBondType(opinion.proposal().bondType().name());
        row.setProposalOutcome(opinion.proposal().proposedOutcome().name());
        row.setRuleSetVersion(opinion.ruleSetVersion());
        row.setReasonCodes(opinion.reasonCodes().stream().map(Enum::name).toList());
        row.setProposedAt(opinion.proposedAt().toString());
        row.setDecision(opinion.decision() == null ? null : opinion.decision().name());
        row.setDecidedBySub(opinion.decidedBySub());
        row.setDecidedAt(string(opinion.decidedAt()));
        return row;
    }

    KycFile toDomain(List<KycFileEntity> rows) {
        KycFileEntity meta = rows.stream()
                .filter(row -> FILE_ENTITY.equals(row.getEntity()))
                .findFirst()
                .orElse(null);
        if (meta == null) {
            return null;
        }
        UUID fileId = UUID.fromString(meta.getFileId());
        List<DocumentSlot> slots = rows.stream()
                .filter(row -> DOCUMENT_ENTITY.equals(row.getEntity()))
                .map(row -> new DocumentSlot(DocumentType.valueOf(row.getDocType()), documentFromRow(meta, row)))
                .toList();
        KycFileEntity identityRow = rows.stream()
                .filter(row -> IDENTITY_ENTITY.equals(row.getEntity()))
                .findFirst()
                .orElse(null);
        KycFileEntity opinionRow = rows.stream()
                .filter(row -> OPINION_ENTITY.equals(row.getEntity()))
                .findFirst()
                .orElse(null);
        return new KycFile(
                fileId,
                UUID.fromString(meta.getMemberId()),
                KycFileStatus.valueOf(meta.getStatus()),
                ExtractionMode.valueOf(meta.getExtractionMode()),
                meta.getOpenedBySub(),
                Instant.parse(meta.getOpenedAt()),
                Instant.parse(meta.getUpdatedAt()),
                meta.getVersion(),
                slots,
                identityRow == null ? null : identityFromRow(meta, identityRow),
                opinionRow == null ? null : opinionFromRow(opinionRow));
    }

    KycFileEntity accessRecord(AccessRecord access) {
        KycFileEntity row = base("FILE#" + access.fileId(), accessSortKey(access), ACCESS_ENTITY);
        row.setFileId(access.fileId().toString());
        row.setDocumentId(access.documentId().toString());
        row.setAccessId(access.accessId().toString());
        row.setAccessedAt(access.accessedAt().toString());
        row.setActorSub(access.actorSub());
        row.setActorRole(access.actorRole().name());
        row.setChannel(access.channel().name());
        row.setGrantId(access.grantId());
        return row;
    }

    static String accessSortKey(AccessRecord access) {
        return "ACCESS#" + access.accessedAt() + "#" + access.accessId();
    }

    static KycFileEntity base(String pk, String sk, String entity) {
        KycFileEntity row = new KycFileEntity();
        row.setPk(pk);
        row.setSk(sk);
        row.setEntity(entity);
        return row;
    }

    private Document documentFromRow(KycFileEntity file, KycFileEntity row) {
        ExtractedFields extracted = row.getExtractedEnc() == null
                ? null
                : decodeExtractedFields(encryption.decrypt(toFileContext(file), row.getExtractedEnc()));
        return new Document(
                UUID.fromString(row.getDocumentId()),
                DocumentType.valueOf(row.getDocType()),
                DocumentStatus.valueOf(row.getStatus()),
                row.getS3Key(),
                row.getS3VersionId(),
                row.getSha256(),
                instant(row.getUploadUrlExpiresAt()),
                extracted,
                enumSet(row.getMismatches(), DocumentMismatch.class),
                row.getFaceSimilarity(),
                row.getReaders() == null ? java.util.Set.of() : java.util.Set.copyOf(row.getReaders()),
                row.getAttempts() == null ? 0 : row.getAttempts(),
                instant(row.getProcessedAt()));
    }

    private ConfirmedIdentity identityFromRow(KycFileEntity file, KycFileEntity row) {
        KycFile context = toFileContext(file);
        return new ConfirmedIdentity(
                new String(encryption.decrypt(context, row.getNamesEnc()), java.nio.charset.StandardCharsets.UTF_8),
                new String(encryption.decrypt(context, row.getIdNumberEnc()), java.nio.charset.StandardCharsets.UTF_8),
                Instant.parse(new String(
                        encryption.decrypt(context, row.getBirthDateEnc()), java.nio.charset.StandardCharsets.UTF_8)),
                Instant.parse(new String(
                        encryption.decrypt(context, row.getExpiryDateEnc()), java.nio.charset.StandardCharsets.UTF_8)),
                Boolean.TRUE.equals(row.getCheckDigitValid()),
                row.getConfirmedBySub(),
                Instant.parse(row.getConfirmedAt()));
    }

    private static BondOpinion opinionFromRow(KycFileEntity row) {
        List<BondReasonCode> reasons = row.getReasonCodes() == null
                ? List.of()
                : row.getReasonCodes().stream().map(BondReasonCode::valueOf).toList();
        return new BondOpinion(
                new BondProposal(
                        BondType.valueOf(row.getProposalBondType()),
                        com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision.valueOf(
                                row.getProposalOutcome())),
                row.getRuleSetVersion(),
                reasons,
                Instant.parse(row.getProposedAt()),
                row.getDecision() == null
                        ? null
                        : com.solidariaplus.membership.smartkyconboarding.domain.model.BondDecision.valueOf(
                                row.getDecision()),
                row.getDecidedBySub(),
                instant(row.getDecidedAt()));
    }

    private static KycFile toFileContext(KycFileEntity meta) {
        return new KycFile(
                UUID.fromString(meta.getFileId()),
                UUID.fromString(meta.getMemberId()),
                KycFileStatus.OPEN,
                ExtractionMode.MANUAL,
                meta.getOpenedBySub(),
                Instant.parse(meta.getOpenedAt()),
                Instant.parse(meta.getUpdatedAt()),
                1,
                List.of(new DocumentSlot(
                        DocumentType.IDENTITY_CARD_FRONT,
                        Document.awaitingUpload(UUID.fromString(meta.getFileId()), DocumentType.IDENTITY_CARD_FRONT))),
                null,
                null);
    }

    private static byte[] encodeExtractedFields(ExtractedFields fields) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeUTF(fields.names());
                out.writeUTF(fields.idNumber());
                out.writeUTF(fields.birthDate().toString());
                out.writeUTF(fields.expiryDate().toString());
            }
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static ExtractedFields decodeExtractedFields(byte[] bytes) {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            return new ExtractedFields(
                    input.readUTF(), input.readUTF(), Instant.parse(input.readUTF()), Instant.parse(input.readUTF()));
        } catch (IOException exception) {
            throw new IllegalArgumentException("Invalid encrypted extraction payload", exception);
        }
    }

    private static <E extends Enum<E>> java.util.Set<E> enumSet(List<String> values, Class<E> type) {
        if (values == null) {
            return java.util.Set.of();
        }
        return values.stream().map(value -> Enum.valueOf(type, value)).collect(java.util.stream.Collectors.toSet());
    }

    private static String string(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    private static Instant instant(String value) {
        return value == null ? null : Instant.parse(value);
    }
}

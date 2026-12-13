package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import java.util.List;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/** Typed superset row for the D-01 single-table records. Unused attributes remain sparse. */
@DynamoDbBean
public class KycFileEntity {
    private String pk;
    private String sk;
    private String entity;
    private String gsi1pk;
    private String gsi1sk;
    private String gsi2pk;
    private String gsi2sk;
    private String fileId;
    private String memberId;
    private String documentId;
    private String status;
    private String extractionMode;
    private String openedBySub;
    private String openedAt;
    private String updatedAt;
    private Integer version;
    private String docType;
    private String s3Key;
    private String s3VersionId;
    private String sha256;
    private String uploadUrlExpiresAt;
    private byte[] extractedEnc;
    private byte[] namesEnc;
    private byte[] idNumberEnc;
    private byte[] birthDateEnc;
    private byte[] expiryDateEnc;
    private String idNumberBlindIndex;
    private Boolean checkDigitValid;
    private String confirmedBySub;
    private String confirmedAt;
    private String proposalBondType;
    private String proposalOutcome;
    private String ruleSetVersion;
    private List<String> reasonCodes;
    private String proposedAt;
    private String decision;
    private String decidedBySub;
    private String decidedAt;
    private List<String> mismatches;
    private Double faceSimilarity;
    private List<String> readers;
    private Integer attempts;
    private String processedAt;
    private String retentionExpiresAt;
    private String jobId;
    private String accessedAt;
    private String accessId;
    private String actorSub;
    private String actorRole;
    private String channel;
    private String grantId;
    private String cloudEvent;
    private String auditRecord;
    private Long expiresAt;

    @DynamoDbPartitionKey
    @DynamoDbAttribute("PK")
    public String getPk() {
        return pk;
    }

    public void setPk(String pk) {
        this.pk = pk;
    }

    @DynamoDbSortKey
    @DynamoDbAttribute("SK")
    public String getSk() {
        return sk;
    }

    public void setSk(String sk) {
        this.sk = sk;
    }

    @DynamoDbSecondaryPartitionKey(indexNames = "GSI1")
    @DynamoDbAttribute("GSI1PK")
    public String getGsi1pk() {
        return gsi1pk;
    }

    public void setGsi1pk(String gsi1pk) {
        this.gsi1pk = gsi1pk;
    }

    @DynamoDbSecondarySortKey(indexNames = "GSI1")
    @DynamoDbAttribute("GSI1SK")
    public String getGsi1sk() {
        return gsi1sk;
    }

    public void setGsi1sk(String gsi1sk) {
        this.gsi1sk = gsi1sk;
    }

    @DynamoDbSecondaryPartitionKey(indexNames = "GSI2")
    @DynamoDbAttribute("GSI2PK")
    public String getGsi2pk() {
        return gsi2pk;
    }

    public void setGsi2pk(String gsi2pk) {
        this.gsi2pk = gsi2pk;
    }

    @DynamoDbSecondarySortKey(indexNames = "GSI2")
    @DynamoDbAttribute("GSI2SK")
    public String getGsi2sk() {
        return gsi2sk;
    }

    public void setGsi2sk(String gsi2sk) {
        this.gsi2sk = gsi2sk;
    }

    public String getEntity() {
        return entity;
    }

    public void setEntity(String entity) {
        this.entity = entity;
    }

    public String getFileId() {
        return fileId;
    }

    public void setFileId(String fileId) {
        this.fileId = fileId;
    }

    public String getMemberId() {
        return memberId;
    }

    public void setMemberId(String memberId) {
        this.memberId = memberId;
    }

    public String getDocumentId() {
        return documentId;
    }

    public void setDocumentId(String documentId) {
        this.documentId = documentId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getExtractionMode() {
        return extractionMode;
    }

    public void setExtractionMode(String extractionMode) {
        this.extractionMode = extractionMode;
    }

    public String getOpenedBySub() {
        return openedBySub;
    }

    public void setOpenedBySub(String openedBySub) {
        this.openedBySub = openedBySub;
    }

    public String getOpenedAt() {
        return openedAt;
    }

    public void setOpenedAt(String openedAt) {
        this.openedAt = openedAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public String getDocType() {
        return docType;
    }

    public void setDocType(String docType) {
        this.docType = docType;
    }

    public String getS3Key() {
        return s3Key;
    }

    public void setS3Key(String s3Key) {
        this.s3Key = s3Key;
    }

    public String getS3VersionId() {
        return s3VersionId;
    }

    public void setS3VersionId(String s3VersionId) {
        this.s3VersionId = s3VersionId;
    }

    public String getSha256() {
        return sha256;
    }

    public void setSha256(String sha256) {
        this.sha256 = sha256;
    }

    public String getUploadUrlExpiresAt() {
        return uploadUrlExpiresAt;
    }

    public void setUploadUrlExpiresAt(String uploadUrlExpiresAt) {
        this.uploadUrlExpiresAt = uploadUrlExpiresAt;
    }

    public byte[] getExtractedEnc() {
        return extractedEnc;
    }

    public void setExtractedEnc(byte[] extractedEnc) {
        this.extractedEnc = extractedEnc;
    }

    public byte[] getNamesEnc() {
        return namesEnc;
    }

    public void setNamesEnc(byte[] namesEnc) {
        this.namesEnc = namesEnc;
    }

    public byte[] getIdNumberEnc() {
        return idNumberEnc;
    }

    public void setIdNumberEnc(byte[] idNumberEnc) {
        this.idNumberEnc = idNumberEnc;
    }

    public byte[] getBirthDateEnc() {
        return birthDateEnc;
    }

    public void setBirthDateEnc(byte[] birthDateEnc) {
        this.birthDateEnc = birthDateEnc;
    }

    public byte[] getExpiryDateEnc() {
        return expiryDateEnc;
    }

    public void setExpiryDateEnc(byte[] expiryDateEnc) {
        this.expiryDateEnc = expiryDateEnc;
    }

    public String getIdNumberBlindIndex() {
        return idNumberBlindIndex;
    }

    public void setIdNumberBlindIndex(String idNumberBlindIndex) {
        this.idNumberBlindIndex = idNumberBlindIndex;
    }

    public Boolean getCheckDigitValid() {
        return checkDigitValid;
    }

    public void setCheckDigitValid(Boolean checkDigitValid) {
        this.checkDigitValid = checkDigitValid;
    }

    public String getConfirmedBySub() {
        return confirmedBySub;
    }

    public void setConfirmedBySub(String confirmedBySub) {
        this.confirmedBySub = confirmedBySub;
    }

    public String getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(String confirmedAt) {
        this.confirmedAt = confirmedAt;
    }

    public String getProposalBondType() {
        return proposalBondType;
    }

    public void setProposalBondType(String proposalBondType) {
        this.proposalBondType = proposalBondType;
    }

    public String getProposalOutcome() {
        return proposalOutcome;
    }

    public void setProposalOutcome(String proposalOutcome) {
        this.proposalOutcome = proposalOutcome;
    }

    public String getRuleSetVersion() {
        return ruleSetVersion;
    }

    public void setRuleSetVersion(String ruleSetVersion) {
        this.ruleSetVersion = ruleSetVersion;
    }

    public List<String> getReasonCodes() {
        return reasonCodes;
    }

    public void setReasonCodes(List<String> reasonCodes) {
        this.reasonCodes = reasonCodes;
    }

    public String getProposedAt() {
        return proposedAt;
    }

    public void setProposedAt(String proposedAt) {
        this.proposedAt = proposedAt;
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public String getDecidedBySub() {
        return decidedBySub;
    }

    public void setDecidedBySub(String decidedBySub) {
        this.decidedBySub = decidedBySub;
    }

    public String getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(String decidedAt) {
        this.decidedAt = decidedAt;
    }

    public List<String> getMismatches() {
        return mismatches;
    }

    public void setMismatches(List<String> mismatches) {
        this.mismatches = mismatches;
    }

    public Double getFaceSimilarity() {
        return faceSimilarity;
    }

    public void setFaceSimilarity(Double faceSimilarity) {
        this.faceSimilarity = faceSimilarity;
    }

    public List<String> getReaders() {
        return readers;
    }

    public void setReaders(List<String> readers) {
        this.readers = readers;
    }

    public Integer getAttempts() {
        return attempts;
    }

    public void setAttempts(Integer attempts) {
        this.attempts = attempts;
    }

    public String getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(String processedAt) {
        this.processedAt = processedAt;
    }

    public String getRetentionExpiresAt() {
        return retentionExpiresAt;
    }

    public void setRetentionExpiresAt(String retentionExpiresAt) {
        this.retentionExpiresAt = retentionExpiresAt;
    }

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }

    public String getAccessedAt() {
        return accessedAt;
    }

    public void setAccessedAt(String accessedAt) {
        this.accessedAt = accessedAt;
    }

    public String getAccessId() {
        return accessId;
    }

    public void setAccessId(String accessId) {
        this.accessId = accessId;
    }

    public String getActorSub() {
        return actorSub;
    }

    public void setActorSub(String actorSub) {
        this.actorSub = actorSub;
    }

    public String getActorRole() {
        return actorRole;
    }

    public void setActorRole(String actorRole) {
        this.actorRole = actorRole;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public String getGrantId() {
        return grantId;
    }

    public void setGrantId(String grantId) {
        this.grantId = grantId;
    }

    public String getCloudEvent() {
        return cloudEvent;
    }

    public void setCloudEvent(String cloudEvent) {
        this.cloudEvent = cloudEvent;
    }

    public String getAuditRecord() {
        return auditRecord;
    }

    public void setAuditRecord(String auditRecord) {
        this.auditRecord = auditRecord;
    }

    public Long getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Long expiresAt) {
        this.expiresAt = expiresAt;
    }
}

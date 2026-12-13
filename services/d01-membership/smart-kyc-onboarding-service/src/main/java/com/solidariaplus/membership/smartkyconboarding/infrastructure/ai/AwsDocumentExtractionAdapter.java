package com.solidariaplus.membership.smartkyconboarding.infrastructure.ai;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondEvidenceOutcome;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Document;
import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.DocumentExtractionPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;

/** Bridges storage and AWS AI clients to the application-facing extraction port. */
@Component
public class AwsDocumentExtractionAdapter implements DocumentExtractionPort {
    private static final Pattern ID_NUMBER = Pattern.compile("\\b\\d{10}\\b");
    private static final Pattern DATE =
            Pattern.compile("\\b(?:\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[/-]\\d{1,2}[/-]\\d{4})\\b");
    private static final String FIELD_PROMPT =
            "Extract the Ecuadorian identity fields from this document. Return only JSON with exactly "
                    + "the keys names, idNumber, birthDate, expiryDate. Dates must use YYYY-MM-DD.";
    private static final String BOND_PROMPT =
            "Assess the bond evidence document. Return only JSON with bondType and outcome, using exactly one "
                    + "BondType enum and one BondEvidenceOutcome enum value.";

    private final S3Client s3;
    private final String bucket;
    private final KycFileRepositoryPort repository;
    private final TextractAdapter textract;
    private final BedrockNovaAdapter nova;
    private final RekognitionAdapter rekognition;
    private final AiResilience resilience;

    public AwsDocumentExtractionAdapter(
            S3Client s3,
            com.solidariaplus.membership.smartkyconboarding.infrastructure.config.AppProperties properties,
            KycFileRepositoryPort repository,
            TextractAdapter textract,
            BedrockNovaAdapter nova,
            RekognitionAdapter rekognition,
            AiResilience resilience) {
        this.s3 = s3;
        this.bucket = properties.getStorage().getBucket();
        this.repository = repository;
        this.textract = textract;
        this.nova = nova;
        this.rekognition = rekognition;
        this.resilience = resilience;
    }

    @Override
    public ExtractedFields extractWithTextract(UUID documentId, String objectKey) {
        return parseFields(new String(textract.analyzeDocument(load(objectKey)), StandardCharsets.UTF_8));
    }

    @Override
    public ExtractedFields extractWithNovaLite(UUID documentId, String objectKey, ExtractedFields textractFields) {
        String prompt = FIELD_PROMPT + " The first-pass extracted fields were: names="
                + textractFields.names()
                + ", idNumber=" + textractFields.idNumber()
                + ", birthDate=" + textractFields.birthDate()
                + ", expiryDate=" + textractFields.expiryDate() + ".";
        return parseFields(nova.extractFields(prompt, load(objectKey)));
    }

    @Override
    public Double compareFaces(UUID kycFileId, UUID documentId, String objectKey) {
        KycFile file = repository
                .findById(kycFileId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "KYC file not found"));
        Document identityDocument = file.documents().stream()
                .filter(document -> document.docType() == DocumentType.IDENTITY_CARD_FRONT)
                .findFirst()
                .orElseThrow(() -> new AiTransientException("Identity document is not available for comparison", null));
        if (identityDocument.s3Key() == null) {
            throw new AiTransientException("Identity document has not been uploaded for comparison", null);
        }
        return rekognition.compareFaces(load(objectKey), load(identityDocument.s3Key()));
    }

    @Override
    public boolean isNovaLiteAvailable() {
        return !resilience.isCircuitOpen(BedrockNovaAdapter.DEPENDENCY);
    }

    @Override
    public boolean isRekognitionAvailable() {
        return !resilience.isCircuitOpen(RekognitionAdapter.DEPENDENCY);
    }

    @Override
    public BondEvidenceAssessment assessBondEvidence(UUID documentId, String objectKey) {
        String response = nova.extractFields(BOND_PROMPT, load(objectKey));
        String type = jsonField(response, "bondType");
        String outcome = jsonField(response, "outcome");
        try {
            return new BondEvidenceAssessment(BondType.valueOf(type), BondEvidenceOutcome.valueOf(outcome));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new AiTransientException("Nova Lite returned an invalid bond evidence assessment", exception);
        }
    }

    private byte[] load(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new IllegalArgumentException("Object key is required");
        }
        return resilience.execute(
                "S3 document read",
                () -> s3.getObjectAsBytes(GetObjectRequest.builder()
                                .bucket(bucket)
                                .key(objectKey)
                                .build())
                        .asByteArray());
    }

    private static ExtractedFields parseFields(String text) {
        String names = field(text, "names", "name", "nombres", "apellidos");
        String idNumber = field(text, "idNumber", "cedula", "cédula", "identity");
        List<Instant> dates = findDates(text);
        String birth = field(text, "birthDate", "birth", "nacimiento", "fecha de nacimiento");
        String expiry = field(text, "expiryDate", "expiration", "caducidad", "vencimiento");
        Instant birthDate = parseDate(birth);
        Instant expiryDate = parseDate(expiry);
        if (birthDate == null && !dates.isEmpty()) {
            birthDate = dates.getFirst();
        }
        if (expiryDate == null && dates.size() > 1) {
            expiryDate = dates.getLast();
        }
        Matcher numberMatcher = ID_NUMBER.matcher(text);
        if (idNumber == null && numberMatcher.find()) {
            idNumber = numberMatcher.group();
        }
        if (names == null || idNumber == null || birthDate == null || expiryDate == null) {
            throw new DomainException(
                    ErrorCode.EXTRACTION_INVALID, "Document text does not contain required identity fields");
        }
        return new ExtractedFields(names, idNumber, birthDate, expiryDate);
    }

    private static String field(String text, String... names) {
        for (String name : names) {
            Pattern pattern = Pattern.compile("(?im)^\\s*" + Pattern.quote(name) + "\\s*[:=-]\\s*(.+?)\\s*$");
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                return matcher.group(1).replaceAll("[\\\"{},]", "").strip();
            }
            String json = jsonField(text, name);
            if (json != null) {
                return json;
            }
        }
        return null;
    }

    private static String jsonField(String text, String key) {
        Matcher matcher = Pattern.compile(
                        "\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"", Pattern.CASE_INSENSITIVE)
                .matcher(text);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private static List<Instant> findDates(String text) {
        Matcher matcher = DATE.matcher(text);
        List<Instant> dates = new ArrayList<>();
        while (matcher.find()) {
            Instant date = parseDate(matcher.group());
            if (date != null && !dates.contains(date)) {
                dates.add(date);
            }
        }
        return dates;
    }

    private static Instant parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String date = value.strip();
        DateTimeFormatter[] formats = {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ROOT),
            DateTimeFormatter.ofPattern("d-M-uuuu", Locale.ROOT)
        };
        for (DateTimeFormatter format : formats) {
            try {
                return LocalDate.parse(date, format).atStartOfDay().toInstant(ZoneOffset.UTC);
            } catch (DateTimeParseException ignored) {
                // Try the next supported printed-document date format.
            }
        }
        return null;
    }
}

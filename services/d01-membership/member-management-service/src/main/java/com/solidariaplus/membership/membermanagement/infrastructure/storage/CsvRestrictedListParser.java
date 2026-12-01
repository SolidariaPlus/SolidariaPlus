package com.solidariaplus.membership.membermanagement.infrastructure.storage;

import com.solidariaplus.membership.membermanagement.domain.error.InvalidRestrictedListException;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedEntry;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListParser;
import com.solidariaplus.membership.membermanagement.domain.service.IdentityNumberRules;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

/**
 * CSV in UTF-8 with the header {@code entry_ref,identity_number,full_name}. Each row needs a unique
 * reference and an identity number, a name or both.
 */
@Component
public class CsvRestrictedListParser implements RestrictedListParser {
    private static final List<String> HEADER = List.of("entry_ref", "identity_number", "full_name");
    private static final Pattern REFERENCE = Pattern.compile("^[A-Za-z0-9._:/-]{1,64}$");
    // The reference is published, so it must not carry personal data.
    private static final Pattern TEN_DIGITS = Pattern.compile("[0-9]{10}");
    private static final int MAX_ENTRIES = 10_000;

    @Override
    public List<RestrictedEntry> parse(byte[] content) {
        CSVFormat format = CSVFormat.RFC4180
                .builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(true)
                .setIgnoreEmptyLines(true)
                .get();
        try (Reader reader = new StringReader(decode(content));
                CSVParser csv = format.parse(reader)) {
            if (!csv.getHeaderNames().equals(HEADER)) {
                throw new InvalidRestrictedListException("HEADER");
            }
            return entries(csv);
        } catch (IOException | IllegalArgumentException | java.io.UncheckedIOException e) {
            throw new InvalidRestrictedListException("FORMAT");
        }
    }

    private static List<RestrictedEntry> entries(CSVParser csv) {
        List<RestrictedEntry> entries = new ArrayList<>();
        Set<String> references = new HashSet<>();
        for (CSVRecord row : csv) {
            if (!row.isConsistent() || entries.size() >= MAX_ENTRIES) {
                throw new InvalidRestrictedListException(row.isConsistent() ? "TOO_MANY_ENTRIES" : "FORMAT");
            }
            RestrictedEntry entry = entry(row);
            if (!references.add(entry.entryRef())) {
                throw new InvalidRestrictedListException("DUPLICATE_REFERENCE");
            }
            entries.add(entry);
        }
        if (entries.isEmpty()) {
            throw new InvalidRestrictedListException("EMPTY");
        }
        return entries;
    }

    private static RestrictedEntry entry(CSVRecord row) {
        String reference = row.get("entry_ref");
        String identityNumber = blankToNull(row.get("identity_number"));
        String fullName = blankToNull(row.get("full_name"));
        if (!REFERENCE.matcher(reference).matches() || revealsPerson(reference, fullName)) {
            throw new InvalidRestrictedListException("REFERENCE");
        }
        if (identityNumber == null && fullName == null) {
            throw new InvalidRestrictedListException("NO_PERSON");
        }
        if (identityNumber != null && !IdentityNumberRules.isValid(identityNumber)) {
            throw new InvalidRestrictedListException("IDENTITY_NUMBER");
        }
        return new RestrictedEntry(reference, identityNumber, fullName);
    }

    private static boolean revealsPerson(String reference, String fullName) {
        if (TEN_DIGITS.matcher(reference).find()) {
            return true;
        }
        if (fullName == null) {
            return false;
        }
        String upper = reference.toUpperCase(Locale.ROOT);
        return java.util.Arrays.stream(fullName.toUpperCase(Locale.ROOT).split("\\s+"))
                .anyMatch(word -> word.length() >= 4 && upper.contains(word));
    }

    private static String blankToNull(String value) {
        return value.isBlank() ? null : value;
    }

    private static String decode(byte[] content) {
        try {
            String text = StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(ByteBuffer.wrap(content))
                    .toString();
            // Spreadsheets often write a byte order mark.
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw new InvalidRestrictedListException("ENCODING");
        }
    }
}

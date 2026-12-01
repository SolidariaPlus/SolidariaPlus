package com.solidariaplus.membership.membermanagement.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.membership.membermanagement.domain.error.InvalidRestrictedListException;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedEntry;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CsvRestrictedListParserTest {
    private static final String HEADER = "entry_ref,identity_number,full_name\n";
    private final CsvRestrictedListParser parser = new CsvRestrictedListParser();

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void readsQuotedNamesOptionalValuesAndAByteOrderMark() {
        var entries =
                parser.parse(bytes("\uFEFF" + HEADER + "UN-2026-1,1710034065,\n" + "UN-2026-2,,\"Mora Vera, Ana\"\n"));

        assertThat(entries)
                .containsExactly(
                        new RestrictedEntry("UN-2026-1", "1710034065", null),
                        new RestrictedEntry("UN-2026-2", null, "Mora Vera, Ana"));
        assertThat(entries.getFirst().toString()).doesNotContain("1710034065");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "ref,id,name~A,1710034065,X | HEADER",
                "HEADER~ | EMPTY",
                "HEADER~A,1710034065 | FORMAT",
                "HEADER~A,,X~A,,Y | DUPLICATE_REFERENCE",
                "HEADER~A,, | NO_PERSON",
                "HEADER~A,1234567890, | IDENTITY_NUMBER",
                "HEADER~has space,,Ana | REFERENCE",
                "HEADER~ID-1710034065,,Ana | REFERENCE",
                "HEADER~ref-ZAMBRANO,,Carlos Zambrano | REFERENCE"
            })
    void rejectsAnInvalidFileWithAReasonCode(String file, String reason) {
        String content = file.replace("HEADER~", HEADER).replace('~', '\n');

        assertThatThrownBy(() -> parser.parse(bytes(content)))
                .isInstanceOfSatisfying(
                        InvalidRestrictedListException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
    }

    @Test
    void rejectsContentThatIsNotUtf8() {
        assertThatThrownBy(() -> parser.parse(new byte[] {(byte) 0xC3, (byte) 0x28}))
                .isInstanceOf(InvalidRestrictedListException.class);
    }
}

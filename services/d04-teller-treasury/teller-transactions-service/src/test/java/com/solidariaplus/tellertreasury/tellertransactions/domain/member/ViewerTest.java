package com.solidariaplus.tellertreasury.tellertransactions.domain.member;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.MEMBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ViewerTest {

    @Test
    void masksTheMemberForATeller() {
        Viewer teller = new Viewer(ViewerRole.TELLER, null);

        assertThat(teller.referenceOf(MEMBER)).isEqualTo("****3f3d");
        assertThatCode(() -> teller.ensureCanRead(MEMBER)).doesNotThrowAnyException();
    }

    @Test
    void showsTheWholeMemberToTheBoard() {
        assertThat(new Viewer(ViewerRole.BOARD, null).referenceOf(MEMBER))
                .isEqualTo(MEMBER.value().toString());
    }

    @Test
    void aMemberOnlyReadsTheirOwnData() {
        Viewer member = new Viewer(ViewerRole.MEMBER, MEMBER);

        assertThatCode(() -> member.ensureCanRead(MEMBER)).doesNotThrowAnyException();
        assertThatThrownBy(() -> member.ensureCanRead(new MemberId(UUID.randomUUID())))
                .extracting("code")
                .isEqualTo(DomainException.Code.NOT_FOUND);
        assertThatThrownBy(() -> new Viewer(ViewerRole.MEMBER, null)).isInstanceOf(DomainException.class);
    }
}

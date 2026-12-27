package com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import java.nio.charset.StandardCharsets;
import java.util.random.RandomGenerator;

/** One-time code of the member app. */
public record WithdrawalCode(String value) {

    public WithdrawalCode {
        if (value == null || !value.matches("\\d{6}")) {
            throw new DomainException(DomainException.Code.TELLER_WITHDRAWAL_CODE_INVALID, "Invalid withdrawal code");
        }
    }

    public static WithdrawalCode generate(RandomGenerator random) {
        return new WithdrawalCode("%06d".formatted(random.nextInt(1_000_000)));
    }

    public byte[] signedContent(MemberId member) {
        return (member.value() + "|" + value).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {
        return "WithdrawalCode[******]";
    }
}

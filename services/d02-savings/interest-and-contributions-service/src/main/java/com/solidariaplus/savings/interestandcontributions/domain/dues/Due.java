package com.solidariaplus.savings.interestandcontributions.domain.dues;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;
import java.util.UUID;

/**
 * A due of a member; {@code (memberId, type, period)} is its natural key. {@code period} is YYYY-MM for ordinary dues
 * and the minutes number for extraordinary ones.
 */
public record Due(
        UUID dueId,
        UUID memberId,
        DueType type,
        String period,
        LocalDate dueDate,
        MoneyCents amount,
        MoneyCents outstanding,
        MinutesReference minutes) {

    public Due {
        Objects.requireNonNull(dueId, "dueId");
        Objects.requireNonNull(memberId, "memberId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(dueDate, "dueDate");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(outstanding, "outstanding");
        if (amount.isZero() || outstanding.compareTo(amount) > 0) {
            throw invalid("The outstanding amount of a due is between 0 and its amount, which is positive");
        }
        if (type == DueType.EXTRAORDINARY && minutes == null) {
            throw new DomainException(
                    DomainException.Code.INVALID_MINUTES_REFERENCE, "An extraordinary due cites its minutes");
        }
        if (type == DueType.ORDINARY && minutes != null) {
            throw invalid("An ordinary due has no minutes");
        }
    }

    public static Due ordinary(UUID dueId, UUID memberId, YearMonth period, MoneyCents amount, LocalDate dueDate) {
        return new Due(dueId, memberId, DueType.ORDINARY, period.toString(), dueDate, amount, amount, null);
    }

    public static Due extraordinary(
            UUID dueId, UUID memberId, MoneyCents amount, LocalDate dueDate, MinutesReference minutes) {
        Objects.requireNonNull(minutes, "minutes");
        return new Due(dueId, memberId, DueType.EXTRAORDINARY, minutes.number(), dueDate, amount, amount, minutes);
    }

    public boolean isPaid() {
        return outstanding.isZero();
    }

    public Due pay(MoneyCents payment) {
        if (payment.compareTo(outstanding) > 0) {
            throw invalid("A payment cannot exceed the outstanding amount");
        }
        return withOutstanding(outstanding.minus(payment));
    }

    /** Gives back an amount settled by a payment that was reversed. */
    public Due restore(MoneyCents settled) {
        return withOutstanding(outstanding.plus(settled));
    }

    private Due withOutstanding(MoneyCents value) {
        return new Due(dueId, memberId, type, period, dueDate, amount, value, minutes);
    }

    private static DomainException invalid(String message) {
        return new DomainException(DomainException.Code.VALIDATION_FAILED, message);
    }
}

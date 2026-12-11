package com.payflow.accounts.domain;

import com.payflow.accounts.exception.InvalidAmountException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Helpers for monetary amounts. Money is always BigDecimal with exactly 2 decimals, never double. */
public final class Money {

    public static final int SCALE = 2;

    private Money() {
    }

    /** Returns the amount with scale 2, or throws if it is null, not positive, or has more than 2 decimals. */
    public static BigDecimal positive(BigDecimal amount) {
        if (amount == null) {
            throw new InvalidAmountException("Amount is required");
        }
        if (amount.signum() <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero");
        }
        try {
            // UNNECESSARY = "fail instead of silently rounding": 10.005 is rejected, 10 becomes 10.00.
            return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new InvalidAmountException("Amount cannot have more than " + SCALE + " decimals");
        }
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE);
    }
}

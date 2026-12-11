package com.payflow.accounts.exception;

import java.math.BigDecimal;
import java.util.UUID;

public class InsufficientFundsException extends RuntimeException {

    public InsufficientFundsException(UUID accountId, BigDecimal available, BigDecimal requested) {
        super("Account " + accountId + " has " + available.toPlainString()
                + " available but " + requested.toPlainString() + " was requested");
    }
}

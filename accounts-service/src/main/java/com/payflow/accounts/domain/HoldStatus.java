package com.payflow.accounts.domain;

public enum HoldStatus {
    /** Money is reserved. The only state from which a hold can still change. */
    ACTIVE,
    /** The reservation became a real debit (transfer confirmed). Terminal. */
    CAPTURED,
    /** The reservation was cancelled (transfer compensated). Terminal. */
    RELEASED
}

package com.payflow.accounts.exception;

/** The same hold reference was reused with a different account or amount. */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String reference) {
        super("Reference '" + reference + "' was already used for a different account or amount");
    }
}

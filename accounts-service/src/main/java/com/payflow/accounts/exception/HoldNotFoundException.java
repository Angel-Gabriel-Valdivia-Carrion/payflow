package com.payflow.accounts.exception;

import java.util.UUID;

public class HoldNotFoundException extends RuntimeException {

    public HoldNotFoundException(UUID holdId) {
        super("Hold " + holdId + " not found");
    }
}

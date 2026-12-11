package com.payflow.accounts.exception;

import java.util.UUID;

public class InvalidHoldStateException extends RuntimeException {

    public InvalidHoldStateException(UUID holdId, String currentStatus, String requestedStatus) {
        super("Hold " + holdId + " is " + currentStatus + " and cannot become " + requestedStatus);
    }
}

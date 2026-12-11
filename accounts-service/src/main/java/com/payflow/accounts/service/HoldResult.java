package com.payflow.accounts.service;

import com.payflow.accounts.domain.FundsHold;

/**
 * Outcome of "place hold". {@code created=false} means the reference already existed with the same
 * data, so this was an idempotent replay (HTTP 200 instead of 201).
 */
public record HoldResult(FundsHold hold, boolean created) {
}

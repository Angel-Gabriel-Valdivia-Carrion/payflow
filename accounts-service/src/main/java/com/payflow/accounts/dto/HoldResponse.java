package com.payflow.accounts.dto;

import com.payflow.accounts.domain.HoldStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record HoldResponse(
        UUID id,
        UUID accountId,
        String reference,
        BigDecimal amount,
        HoldStatus status,
        Instant createdAt,
        Instant updatedAt) {
}

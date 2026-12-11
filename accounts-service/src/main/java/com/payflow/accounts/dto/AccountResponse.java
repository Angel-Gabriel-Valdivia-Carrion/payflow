package com.payflow.accounts.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String ownerName,
        BigDecimal balance,
        BigDecimal heldAmount,
        BigDecimal availableBalance,
        Instant createdAt) {
}

package com.payflow.accounts.domain;

import com.payflow.accounts.exception.InvalidHoldStateException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A reservation of money on an account. State machine: ACTIVE -> CAPTURED or ACTIVE -> RELEASED.
 * The unique {@code reference} (later: the transfer id) makes placing a hold idempotent.
 */
@Entity
@Table(name = "funds_holds")
public class FundsHold {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(nullable = false, updatable = false, unique = true, length = 100)
    private String reference;

    @Column(nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HoldStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Required by JPA; use {@link #active} in code. */
    protected FundsHold() {
    }

    public static FundsHold active(UUID accountId, String reference, BigDecimal amount) {
        FundsHold hold = new FundsHold();
        hold.accountId = accountId;
        hold.reference = reference;
        hold.amount = Money.positive(amount);
        hold.status = HoldStatus.ACTIVE;
        return hold;
    }

    public void capture() {
        transitionTo(HoldStatus.CAPTURED);
    }

    public void release() {
        transitionTo(HoldStatus.RELEASED);
    }

    private void transitionTo(HoldStatus target) {
        if (status != HoldStatus.ACTIVE) {
            throw new InvalidHoldStateException(id, status.name(), target.name());
        }
        status = target;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getReference() {
        return reference;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public HoldStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

package com.payflow.accounts.domain;

import com.payflow.accounts.exception.InsufficientFundsException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A bank account. All money rules live HERE (not in the service), so no caller can break them:
 * <ul>
 *   <li>balance: money the customer owns</li>
 *   <li>heldAmount: part of the balance reserved by ACTIVE holds</li>
 *   <li>available = balance - heldAmount</li>
 * </ul>
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_name", nullable = false, length = 120)
    private String ownerName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = Money.zero();

    @Column(name = "held_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal heldAmount = Money.zero();

    /** Optimistic-locking safety net on top of the pessimistic lock used by the services. */
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Required by JPA; use {@link #open(String)} in code. */
    protected Account() {
    }

    public static Account open(String ownerName) {
        Account account = new Account();
        account.ownerName = ownerName;
        return account;
    }

    public void deposit(BigDecimal amount) {
        balance = balance.add(Money.positive(amount));
    }

    /** Reserves money: it stays in the balance but can no longer be spent. */
    public void placeHold(BigDecimal amount) {
        BigDecimal money = Money.positive(amount);
        BigDecimal available = getAvailableBalance();
        if (available.compareTo(money) < 0) {
            throw new InsufficientFundsException(id, available, money);
        }
        heldAmount = heldAmount.add(money);
    }

    /** Turns a reservation into a real debit: money leaves the account. */
    public void captureHold(BigDecimal amount) {
        BigDecimal money = requireHeld(amount);
        heldAmount = heldAmount.subtract(money);
        balance = balance.subtract(money);
    }

    /** Cancels a reservation: the money becomes available again. */
    public void releaseHold(BigDecimal amount) {
        BigDecimal money = requireHeld(amount);
        heldAmount = heldAmount.subtract(money);
    }

    private BigDecimal requireHeld(BigDecimal amount) {
        BigDecimal money = Money.positive(amount);
        if (heldAmount.compareTo(money) < 0) {
            // Not a client error: it means the holds table and the account disagree (a bug).
            throw new IllegalStateException("Account " + id + " has only " + heldAmount.toPlainString()
                    + " held, cannot settle " + money.toPlainString());
        }
        return money;
    }

    public BigDecimal getAvailableBalance() {
        return balance.subtract(heldAmount);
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

    public String getOwnerName() {
        return ownerName;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public BigDecimal getHeldAmount() {
        return heldAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

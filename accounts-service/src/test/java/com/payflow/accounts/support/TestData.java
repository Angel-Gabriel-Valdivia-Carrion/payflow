package com.payflow.accounts.support;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FundsHold;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Builds entities the way the database would have returned them (with id and timestamps),
 * so unit tests do not need a database.
 */
public final class TestData {

    public static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private TestData() {
    }

    public static Account account(UUID id, String balance) {
        Account account = Account.open("Test Owner");
        ReflectionTestUtils.setField(account, "id", id);
        ReflectionTestUtils.setField(account, "createdAt", NOW);
        ReflectionTestUtils.setField(account, "updatedAt", NOW);
        BigDecimal initial = new BigDecimal(balance);
        if (initial.signum() > 0) {
            account.deposit(initial);
        }
        return account;
    }

    /** An ACTIVE hold. Note: it does NOT touch any account, tests set up the account side themselves. */
    public static FundsHold activeHold(UUID id, UUID accountId, String reference, String amount) {
        FundsHold hold = FundsHold.active(accountId, reference, new BigDecimal(amount));
        ReflectionTestUtils.setField(hold, "id", id);
        ReflectionTestUtils.setField(hold, "createdAt", NOW);
        ReflectionTestUtils.setField(hold, "updatedAt", NOW);
        return hold;
    }
}

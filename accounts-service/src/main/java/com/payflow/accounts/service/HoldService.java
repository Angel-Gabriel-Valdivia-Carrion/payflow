package com.payflow.accounts.service;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FundsHold;
import com.payflow.accounts.domain.HoldStatus;
import com.payflow.accounts.domain.Money;
import com.payflow.accounts.exception.AccountNotFoundException;
import com.payflow.accounts.exception.HoldNotFoundException;
import com.payflow.accounts.exception.IdempotencyConflictException;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.FundsHoldRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reserve / capture / release of funds: the building blocks of the transfer Saga (Phase 3).
 *
 * Every operation is idempotent: calling it again with the same input returns the same result and
 * changes nothing. A Saga retries after timeouts, so "apply twice" must never mean "debit twice".
 *
 * Locking: capture/release lock the hold row first, then the account row. placeHold only locks the
 * account (its hold row is brand new, nobody else can lock it). Everyone takes locks in the same
 * order (hold -> account), so there is no lock cycle and no deadlock.
 *
 * A replayed placeHold returns the existing hold whatever its status; callers (the Saga) must read
 * {@code status} in the response instead of assuming "200 means money is still reserved".
 */
@Service
public class HoldService {

    private static final Logger log = LoggerFactory.getLogger(HoldService.class);

    private final AccountRepository accountRepository;
    private final FundsHoldRepository holdRepository;

    public HoldService(AccountRepository accountRepository, FundsHoldRepository holdRepository) {
        this.accountRepository = accountRepository;
        this.holdRepository = holdRepository;
    }

    @Transactional
    public HoldResult placeHold(UUID accountId, BigDecimal amount, String reference) {
        BigDecimal money = Money.positive(amount);

        // Lock FIRST, then look for the reference: two simultaneous requests with the same reference
        // are serialized here, so the second one finds the first one's hold instead of inserting a duplicate.
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));

        Optional<FundsHold> existing = holdRepository.findByReference(reference);
        if (existing.isPresent()) {
            FundsHold hold = existing.get();
            boolean sameRequest = hold.getAccountId().equals(accountId) && hold.getAmount().compareTo(money) == 0;
            if (!sameRequest) {
                throw new IdempotencyConflictException(reference);
            }
            log.info("Hold for reference {} already exists, replaying", reference);
            return new HoldResult(hold, false);
        }

        account.placeHold(money); // throws InsufficientFundsException if available < amount
        FundsHold hold = holdRepository.save(FundsHold.active(accountId, reference, money));
        log.info("Hold {} placed: {} on account {} (reference {})", hold.getId(), money, accountId, reference);
        return new HoldResult(hold, true);
    }

    /** Transfer confirmed: the reserved money really leaves the account. */
    @Transactional
    public FundsHold capture(UUID holdId) {
        FundsHold hold = lockHold(holdId);
        if (hold.getStatus() == HoldStatus.CAPTURED) {
            return hold; // idempotent replay
        }
        hold.capture(); // throws if the hold was RELEASED
        lockAccountOf(hold).captureHold(hold.getAmount());
        log.info("Hold {} captured", holdId);
        return hold;
    }

    /** Transfer compensated: the reserved money becomes available again. */
    @Transactional
    public FundsHold release(UUID holdId) {
        FundsHold hold = lockHold(holdId);
        if (hold.getStatus() == HoldStatus.RELEASED) {
            return hold; // idempotent replay
        }
        hold.release(); // throws if the hold was CAPTURED
        lockAccountOf(hold).releaseHold(hold.getAmount());
        log.info("Hold {} released", holdId);
        return hold;
    }

    @Transactional(readOnly = true)
    public FundsHold get(UUID holdId) {
        return holdRepository.findById(holdId).orElseThrow(() -> new HoldNotFoundException(holdId));
    }

    private FundsHold lockHold(UUID holdId) {
        return holdRepository.findByIdForUpdate(holdId).orElseThrow(() -> new HoldNotFoundException(holdId));
    }

    private Account lockAccountOf(FundsHold hold) {
        return accountRepository.findByIdForUpdate(hold.getAccountId())
                .orElseThrow(() -> new IllegalStateException("Hold " + hold.getId() + " points to a missing account"));
    }
}

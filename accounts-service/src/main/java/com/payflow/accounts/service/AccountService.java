package com.payflow.accounts.service;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.exception.AccountNotFoundException;
import com.payflow.accounts.repository.AccountRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional
    public Account create(String ownerName) {
        Account account = accountRepository.save(Account.open(ownerName));
        log.info("Account {} opened", account.getId());
        return account;
    }

    @Transactional(readOnly = true)
    public Account get(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    /**
     * Locks the account row (FOR UPDATE) before changing the balance, so two simultaneous deposits
     * cannot overwrite each other. No explicit save(): the entity is managed, so JPA flushes the
     * change at commit ("dirty checking").
     */
    @Transactional
    public Account deposit(UUID accountId, BigDecimal amount) {
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
        account.deposit(amount);
        log.info("Deposited {} into account {}", amount, accountId);
        return account;
    }
}

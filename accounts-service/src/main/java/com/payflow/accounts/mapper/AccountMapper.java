package com.payflow.accounts.mapper;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.dto.AccountResponse;
import org.springframework.stereotype.Component;

/** Entities never leave the service layer: the API only ever sees DTOs. */
@Component
public class AccountMapper {

    public AccountResponse toResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getOwnerName(),
                account.getBalance(),
                account.getHeldAmount(),
                account.getAvailableBalance(),
                account.getCreatedAt());
    }
}

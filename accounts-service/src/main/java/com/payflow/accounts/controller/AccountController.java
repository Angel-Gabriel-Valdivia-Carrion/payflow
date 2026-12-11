package com.payflow.accounts.controller;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.dto.AccountResponse;
import com.payflow.accounts.dto.CreateAccountRequest;
import com.payflow.accounts.dto.DepositRequest;
import com.payflow.accounts.mapper.AccountMapper;
import com.payflow.accounts.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;
    private final AccountMapper accountMapper;

    public AccountController(AccountService accountService, AccountMapper accountMapper) {
        this.accountService = accountService;
        this.accountMapper = accountMapper;
    }

    @PostMapping
    @Operation(summary = "Open a new account with zero balance")
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        Account account = accountService.create(request.ownerName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(account.getId())
                .toUri();
        return ResponseEntity.created(location).body(accountMapper.toResponse(account));
    }

    @GetMapping("/{accountId}")
    @Operation(summary = "Get an account with its balance, held amount and available balance")
    public AccountResponse get(@PathVariable UUID accountId) {
        return accountMapper.toResponse(accountService.get(accountId));
    }

    @PostMapping("/{accountId}/deposits")
    @Operation(summary = "Deposit money into an account")
    public AccountResponse deposit(@PathVariable UUID accountId, @Valid @RequestBody DepositRequest request) {
        return accountMapper.toResponse(accountService.deposit(accountId, request.amount()));
    }
}

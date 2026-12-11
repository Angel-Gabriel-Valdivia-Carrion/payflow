package com.payflow.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.exception.AccountNotFoundException;
import com.payflow.accounts.exception.InvalidAmountException;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.support.TestData;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    private static final UUID ID = UUID.randomUUID();

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private AccountService accountService;

    @Test
    void createSavesAnEmptyAccount() {
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Account account = accountService.create("Ana Torres");

        assertThat(account.getOwnerName()).isEqualTo("Ana Torres");
        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void getReturnsTheAccount() {
        Account account = TestData.account(ID, "10.00");
        when(accountRepository.findById(ID)).thenReturn(Optional.of(account));

        assertThat(accountService.get(ID)).isSameAs(account);
    }

    @Test
    void getFailsWhenAccountDoesNotExist() {
        when(accountRepository.findById(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.get(ID)).isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void depositUsesTheLockedAccountAndIncreasesBalance() {
        Account account = TestData.account(ID, "100.00");
        when(accountRepository.findByIdForUpdate(ID)).thenReturn(Optional.of(account));

        Account result = accountService.deposit(ID, new BigDecimal("25.00"));

        assertThat(result.getBalance()).isEqualByComparingTo("125.00");
    }

    @Test
    void depositFailsWhenAccountDoesNotExist() {
        when(accountRepository.findByIdForUpdate(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.deposit(ID, new BigDecimal("1.00")))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void depositRejectsInvalidAmount() {
        Account account = TestData.account(ID, "100.00");
        when(accountRepository.findByIdForUpdate(ID)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> accountService.deposit(ID, new BigDecimal("-1.00")))
                .isInstanceOf(InvalidAmountException.class);
        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
    }
}

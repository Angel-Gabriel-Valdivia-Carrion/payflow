package com.payflow.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FundsHold;
import com.payflow.accounts.domain.HoldStatus;
import com.payflow.accounts.exception.AccountNotFoundException;
import com.payflow.accounts.exception.HoldNotFoundException;
import com.payflow.accounts.exception.IdempotencyConflictException;
import com.payflow.accounts.exception.InsufficientFundsException;
import com.payflow.accounts.exception.InvalidHoldStateException;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.FundsHoldRepository;
import com.payflow.accounts.support.TestData;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HoldServiceTest {

    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID HOLD_ID = UUID.randomUUID();
    private static final String REFERENCE = "transfer-1";

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private FundsHoldRepository holdRepository;

    @InjectMocks
    private HoldService holdService;

    // ---------------------------------------------------------------- placeHold

    @Test
    @DisplayName("placeHold reserves the money and stores an ACTIVE hold")
    void placeHoldCreatesActiveHold() {
        Account account = TestData.account(ACCOUNT_ID, "100.00");
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(holdRepository.findByReference(REFERENCE)).thenReturn(Optional.empty());
        when(holdRepository.save(any(FundsHold.class))).thenAnswer(invocation -> invocation.getArgument(0));

        HoldResult result = holdService.placeHold(ACCOUNT_ID, new BigDecimal("40"), REFERENCE);

        assertThat(result.created()).isTrue();
        assertThat(result.hold().getStatus()).isEqualTo(HoldStatus.ACTIVE);
        assertThat(result.hold().getAmount()).isEqualByComparingTo("40.00");
        assertThat(result.hold().getReference()).isEqualTo(REFERENCE);
        assertThat(account.getHeldAmount()).isEqualByComparingTo("40.00");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("placeHold with the same reference and data is an idempotent replay: nothing changes")
    void placeHoldReplayDoesNothing() {
        Account account = TestData.account(ACCOUNT_ID, "100.00");
        account.placeHold(new BigDecimal("40.00"));
        FundsHold existing = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(holdRepository.findByReference(REFERENCE)).thenReturn(Optional.of(existing));

        HoldResult result = holdService.placeHold(ACCOUNT_ID, new BigDecimal("40.00"), REFERENCE);

        assertThat(result.created()).isFalse();
        assertThat(result.hold()).isSameAs(existing);
        assertThat(account.getHeldAmount()).isEqualByComparingTo("40.00");
        verify(holdRepository, never()).save(any(FundsHold.class));
    }

    @Test
    void placeHoldRejectsReferenceReusedWithDifferentAmount() {
        Account account = TestData.account(ACCOUNT_ID, "100.00");
        FundsHold existing = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(holdRepository.findByReference(REFERENCE)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> holdService.placeHold(ACCOUNT_ID, new BigDecimal("41.00"), REFERENCE))
                .isInstanceOf(IdempotencyConflictException.class);
        verify(holdRepository, never()).save(any(FundsHold.class));
    }

    @Test
    void placeHoldRejectsReferenceReusedOnAnotherAccount() {
        Account account = TestData.account(ACCOUNT_ID, "100.00");
        FundsHold existing = TestData.activeHold(HOLD_ID, UUID.randomUUID(), REFERENCE, "40.00");
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(holdRepository.findByReference(REFERENCE)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> holdService.placeHold(ACCOUNT_ID, new BigDecimal("40.00"), REFERENCE))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void placeHoldFailsWhenAccountDoesNotExist() {
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> holdService.placeHold(ACCOUNT_ID, new BigDecimal("10.00"), REFERENCE))
                .isInstanceOf(AccountNotFoundException.class);
        verifyNoInteractions(holdRepository);
    }

    @Test
    @DisplayName("placeHold with not enough available money saves nothing")
    void placeHoldWithInsufficientFunds() {
        Account account = TestData.account(ACCOUNT_ID, "30.00");
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
        when(holdRepository.findByReference(REFERENCE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> holdService.placeHold(ACCOUNT_ID, new BigDecimal("50.00"), REFERENCE))
                .isInstanceOf(InsufficientFundsException.class);
        verify(holdRepository, never()).save(any(FundsHold.class));
        assertThat(account.getHeldAmount()).isEqualByComparingTo("0.00");
    }

    // ---------------------------------------------------------------- capture

    @Test
    @DisplayName("capture debits the account and marks the hold CAPTURED")
    void captureActiveHold() {
        Account account = TestData.account(ACCOUNT_ID, "100.00");
        account.placeHold(new BigDecimal("40.00"));
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.of(hold));
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));

        FundsHold result = holdService.capture(HOLD_ID);

        assertThat(result.getStatus()).isEqualTo(HoldStatus.CAPTURED);
        assertThat(account.getBalance()).isEqualByComparingTo("60.00");
        assertThat(account.getHeldAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("capturing twice is a no-op: the second call never touches the account")
    void captureIsIdempotent() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        hold.capture();
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.of(hold));

        FundsHold result = holdService.capture(HOLD_ID);

        assertThat(result.getStatus()).isEqualTo(HoldStatus.CAPTURED);
        verifyNoInteractions(accountRepository);
    }

    @Test
    void captureOfReleasedHoldIsRejected() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        hold.release();
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.of(hold));

        assertThatThrownBy(() -> holdService.capture(HOLD_ID)).isInstanceOf(InvalidHoldStateException.class);
        verifyNoInteractions(accountRepository);
    }

    @Test
    void captureOfUnknownHoldFails() {
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> holdService.capture(HOLD_ID)).isInstanceOf(HoldNotFoundException.class);
    }

    @Test
    void captureFailsLoudlyWhenTheAccountIsMissing() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.of(hold));
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> holdService.capture(HOLD_ID)).isInstanceOf(IllegalStateException.class);
    }

    // ---------------------------------------------------------------- release

    @Test
    @DisplayName("release gives the money back and marks the hold RELEASED")
    void releaseActiveHold() {
        Account account = TestData.account(ACCOUNT_ID, "100.00");
        account.placeHold(new BigDecimal("40.00"));
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.of(hold));
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));

        FundsHold result = holdService.release(HOLD_ID);

        assertThat(result.getStatus()).isEqualTo(HoldStatus.RELEASED);
        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void releaseIsIdempotent() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        hold.release();
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.of(hold));

        FundsHold result = holdService.release(HOLD_ID);

        assertThat(result.getStatus()).isEqualTo(HoldStatus.RELEASED);
        verifyNoInteractions(accountRepository);
    }

    @Test
    void releaseOfCapturedHoldIsRejected() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        hold.capture();
        when(holdRepository.findByIdForUpdate(HOLD_ID)).thenReturn(Optional.of(hold));

        assertThatThrownBy(() -> holdService.release(HOLD_ID)).isInstanceOf(InvalidHoldStateException.class);
        verifyNoInteractions(accountRepository);
    }

    // ---------------------------------------------------------------- get

    @Test
    void getReturnsTheHold() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, REFERENCE, "40.00");
        when(holdRepository.findById(HOLD_ID)).thenReturn(Optional.of(hold));

        assertThat(holdService.get(HOLD_ID)).isSameAs(hold);
    }

    @Test
    void getFailsWhenHoldDoesNotExist() {
        when(holdRepository.findById(HOLD_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> holdService.get(HOLD_ID)).isInstanceOf(HoldNotFoundException.class);
    }
}

package com.payflow.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.payflow.accounts.exception.InsufficientFundsException;
import com.payflow.accounts.exception.InvalidAmountException;
import com.payflow.accounts.support.TestData;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccountTest {

    private static final UUID ID = UUID.randomUUID();

    @Test
    @DisplayName("a new account starts with zero balance, nothing held and nothing available")
    void newAccountIsEmpty() {
        Account account = Account.open("Ana");

        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
        assertThat(account.getHeldAmount()).isEqualByComparingTo("0.00");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void depositIncreasesBalanceAndAvailable() {
        Account account = TestData.account(ID, "0");

        account.deposit(new BigDecimal("150.50"));
        account.deposit(new BigDecimal("49.50"));

        assertThat(account.getBalance()).isEqualByComparingTo("200.00");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("200.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-5.00", "10.001"})
    @DisplayName("deposit rejects zero, negative amounts and more than 2 decimals")
    void depositRejectsInvalidAmounts(String amount) {
        Account account = TestData.account(ID, "0");

        assertThatThrownBy(() -> account.deposit(new BigDecimal(amount)))
                .isInstanceOf(InvalidAmountException.class);
        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void depositRejectsNullAmount() {
        Account account = TestData.account(ID, "0");

        assertThatThrownBy(() -> account.deposit(null)).isInstanceOf(InvalidAmountException.class);
    }

    @Test
    @DisplayName("a hold reduces the available balance but not the balance")
    void holdReducesAvailableOnly() {
        Account account = TestData.account(ID, "100.00");

        account.placeHold(new BigDecimal("30.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
        assertThat(account.getHeldAmount()).isEqualByComparingTo("30.00");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("70.00");
    }

    @Test
    void holdCanUseTheWholeAvailableBalance() {
        Account account = TestData.account(ID, "100.00");

        account.placeHold(new BigDecimal("100.00"));

        assertThat(account.getAvailableBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("held money cannot be reserved twice")
    void holdBeyondAvailableIsRejected() {
        Account account = TestData.account(ID, "100.00");
        account.placeHold(new BigDecimal("60.00"));

        assertThatThrownBy(() -> account.placeHold(new BigDecimal("50.00")))
                .isInstanceOf(InsufficientFundsException.class)
                .hasMessageContaining("40.00 available");
        assertThat(account.getHeldAmount()).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("capturing a hold debits the balance and clears the held amount")
    void captureDebitsBalance() {
        Account account = TestData.account(ID, "100.00");
        account.placeHold(new BigDecimal("40.00"));

        account.captureHold(new BigDecimal("40.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("60.00");
        assertThat(account.getHeldAmount()).isEqualByComparingTo("0.00");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("releasing a hold gives the money back without touching the balance")
    void releaseRestoresAvailable() {
        Account account = TestData.account(ID, "100.00");
        account.placeHold(new BigDecimal("40.00"));

        account.releaseHold(new BigDecimal("40.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
        assertThat(account.getHeldAmount()).isEqualByComparingTo("0.00");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("settling more than what is held signals a bug, not a client error")
    void settlingMoreThanHeldIsAnInternalError() {
        Account account = TestData.account(ID, "100.00");
        account.placeHold(new BigDecimal("10.00"));

        assertThatThrownBy(() -> account.captureHold(new BigDecimal("20.00")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> account.releaseHold(new BigDecimal("20.00")))
                .isInstanceOf(IllegalStateException.class);
    }
}

package com.payflow.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.payflow.accounts.exception.InvalidAmountException;
import com.payflow.accounts.exception.InvalidHoldStateException;
import com.payflow.accounts.support.TestData;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FundsHoldTest {

    private static final UUID HOLD_ID = UUID.randomUUID();
    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    @Test
    void newHoldIsActiveWithNormalizedAmount() {
        FundsHold hold = FundsHold.active(ACCOUNT_ID, "ref-1", new BigDecimal("25"));

        assertThat(hold.getStatus()).isEqualTo(HoldStatus.ACTIVE);
        assertThat(hold.getAmount()).isEqualTo(new BigDecimal("25.00"));
        assertThat(hold.getReference()).isEqualTo("ref-1");
        assertThat(hold.getAccountId()).isEqualTo(ACCOUNT_ID);
    }

    @Test
    void holdRejectsNonPositiveAmount() {
        assertThatThrownBy(() -> FundsHold.active(ACCOUNT_ID, "ref-1", BigDecimal.ZERO))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void activeHoldCanBeCaptured() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, "ref-1", "10.00");

        hold.capture();

        assertThat(hold.getStatus()).isEqualTo(HoldStatus.CAPTURED);
    }

    @Test
    void activeHoldCanBeReleased() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, "ref-1", "10.00");

        hold.release();

        assertThat(hold.getStatus()).isEqualTo(HoldStatus.RELEASED);
    }

    @Test
    void capturedHoldCannotBeReleasedOrCapturedAgain() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, "ref-1", "10.00");
        hold.capture();

        assertThatThrownBy(hold::release).isInstanceOf(InvalidHoldStateException.class);
        assertThatThrownBy(hold::capture).isInstanceOf(InvalidHoldStateException.class);
    }

    @Test
    void releasedHoldCannotBeCaptured() {
        FundsHold hold = TestData.activeHold(HOLD_ID, ACCOUNT_ID, "ref-1", "10.00");
        hold.release();

        assertThatThrownBy(hold::capture)
                .isInstanceOf(InvalidHoldStateException.class)
                .hasMessageContaining("RELEASED")
                .hasMessageContaining("CAPTURED");
    }
}

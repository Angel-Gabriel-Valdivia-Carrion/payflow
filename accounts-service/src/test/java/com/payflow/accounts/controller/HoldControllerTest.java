package com.payflow.accounts.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.payflow.accounts.domain.FundsHold;
import com.payflow.accounts.exception.AccountNotFoundException;
import com.payflow.accounts.exception.HoldNotFoundException;
import com.payflow.accounts.exception.IdempotencyConflictException;
import com.payflow.accounts.exception.InsufficientFundsException;
import com.payflow.accounts.exception.InvalidHoldStateException;
import com.payflow.accounts.mapper.HoldMapper;
import com.payflow.accounts.service.HoldResult;
import com.payflow.accounts.service.HoldService;
import com.payflow.accounts.support.TestData;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HoldController.class)
@Import(HoldMapper.class)
class HoldControllerTest {

    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID HOLD_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String BODY = "{\"amount\":40.00,\"reference\":\"transfer-1\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private HoldService holdService;

    private FundsHold activeHold() {
        return TestData.activeHold(HOLD_ID, ACCOUNT_ID, "transfer-1", "40.00");
    }

    @Test
    void placeHoldReturns201WithLocationWhenCreated() throws Exception {
        when(holdService.placeHold(eq(ACCOUNT_ID), any(BigDecimal.class), eq("transfer-1")))
                .thenReturn(new HoldResult(activeHold(), true));

        mockMvc.perform(post("/api/v1/accounts/{id}/holds", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/holds/" + HOLD_ID)))
                .andExpect(jsonPath("$.id").value(HOLD_ID.toString()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.amount").value(40.00));
    }

    @Test
    void placeHoldReturns200OnIdempotentReplay() throws Exception {
        when(holdService.placeHold(eq(ACCOUNT_ID), any(BigDecimal.class), eq("transfer-1")))
                .thenReturn(new HoldResult(activeHold(), false));

        mockMvc.perform(post("/api/v1/accounts/{id}/holds", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(HOLD_ID.toString()));
    }

    @Test
    void placeHoldWithInsufficientFundsReturns422() throws Exception {
        when(holdService.placeHold(eq(ACCOUNT_ID), any(BigDecimal.class), eq("transfer-1")))
                .thenThrow(new InsufficientFundsException(ACCOUNT_ID, new BigDecimal("10.00"), new BigDecimal("40.00")));

        mockMvc.perform(post("/api/v1/accounts/{id}/holds", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void placeHoldOnUnknownAccountReturns404() throws Exception {
        when(holdService.placeHold(eq(ACCOUNT_ID), any(BigDecimal.class), eq("transfer-1")))
                .thenThrow(new AccountNotFoundException(ACCOUNT_ID));

        mockMvc.perform(post("/api/v1/accounts/{id}/holds", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void placeHoldWithReusedReferenceReturns409() throws Exception {
        when(holdService.placeHold(eq(ACCOUNT_ID), any(BigDecimal.class), eq("transfer-1")))
                .thenThrow(new IdempotencyConflictException("transfer-1"));

        mockMvc.perform(post("/api/v1/accounts/{id}/holds", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void placeHoldRejectsBlankReferenceAndZeroAmount() throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{id}/holds", ACCOUNT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":0,\"reference\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists())
                .andExpect(jsonPath("$.errors.reference").exists());
    }

    @Test
    void getHoldReturnsIt() throws Exception {
        when(holdService.get(HOLD_ID)).thenReturn(activeHold());

        mockMvc.perform(get("/api/v1/holds/{id}", HOLD_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value("transfer-1"))
                .andExpect(jsonPath("$.accountId").value(ACCOUNT_ID.toString()));
    }

    @Test
    void getUnknownHoldReturns404() throws Exception {
        when(holdService.get(HOLD_ID)).thenThrow(new HoldNotFoundException(HOLD_ID));

        mockMvc.perform(get("/api/v1/holds/{id}", HOLD_ID))
                .andExpect(status().isNotFound());
    }

    @Test
    void captureReturnsTheCapturedHold() throws Exception {
        FundsHold hold = activeHold();
        hold.capture();
        when(holdService.capture(HOLD_ID)).thenReturn(hold);

        mockMvc.perform(post("/api/v1/holds/{id}/capture", HOLD_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));
    }

    @Test
    void releaseReturnsTheReleasedHold() throws Exception {
        FundsHold hold = activeHold();
        hold.release();
        when(holdService.release(HOLD_ID)).thenReturn(hold);

        mockMvc.perform(post("/api/v1/holds/{id}/release", HOLD_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));
    }

    @Test
    void releaseOfCapturedHoldReturns409() throws Exception {
        when(holdService.release(HOLD_ID)).thenThrow(new InvalidHoldStateException(HOLD_ID, "CAPTURED", "RELEASED"));

        mockMvc.perform(post("/api/v1/holds/{id}/release", HOLD_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_HOLD_STATE"));
    }
}

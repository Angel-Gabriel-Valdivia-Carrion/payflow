package com.payflow.accounts.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.exception.AccountNotFoundException;
import com.payflow.accounts.mapper.AccountMapper;
import com.payflow.accounts.service.AccountService;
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

@WebMvcTest(AccountController.class)
@Import(AccountMapper.class)
class AccountControllerTest {

    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountService accountService;

    @Test
    void createReturns201WithLocationAndBody() throws Exception {
        when(accountService.create("Ana Torres")).thenReturn(TestData.account(ID, "0"));

        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"Ana Torres\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/accounts/" + ID)))
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.balance").value(0.00))
                .andExpect(jsonPath("$.availableBalance").value(0.00));
    }

    @Test
    void createRejectsBlankOwnerName() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.ownerName").exists());
    }

    @Test
    void createRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getReturnsTheAccount() throws Exception {
        Account account = TestData.account(ID, "100.00");
        account.placeHold(new BigDecimal("30.00"));
        when(accountService.get(ID)).thenReturn(account);

        mockMvc.perform(get("/api/v1/accounts/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100.00))
                .andExpect(jsonPath("$.heldAmount").value(30.00))
                .andExpect(jsonPath("$.availableBalance").value(70.00));
    }

    @Test
    void getUnknownAccountReturns404() throws Exception {
        when(accountService.get(ID)).thenThrow(new AccountNotFoundException(ID));

        mockMvc.perform(get("/api/v1/accounts/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void getWithMalformedIdReturns400() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void depositReturnsUpdatedAccount() throws Exception {
        when(accountService.deposit(eq(ID), any(BigDecimal.class))).thenReturn(TestData.account(ID, "125.00"));

        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":25.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(125.00));
    }

    @Test
    void depositRejectsNegativeAmount() throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void depositRejectsMoreThanTwoDecimals() throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.005}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void depositRejectsMissingAmount() throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{id}/deposits", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void unexpectedErrorsDoNotLeakDetails() throws Exception {
        when(accountService.get(ID)).thenThrow(new IllegalStateException("secret internal detail"));

        mockMvc.perform(get("/api/v1/accounts/{id}", ID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }
}

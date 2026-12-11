package com.payflow.accounts.mapper;

import com.payflow.accounts.domain.FundsHold;
import com.payflow.accounts.dto.HoldResponse;
import org.springframework.stereotype.Component;

@Component
public class HoldMapper {

    public HoldResponse toResponse(FundsHold hold) {
        return new HoldResponse(
                hold.getId(),
                hold.getAccountId(),
                hold.getReference(),
                hold.getAmount(),
                hold.getStatus(),
                hold.getCreatedAt(),
                hold.getUpdatedAt());
    }
}

package com.payflow.accounts.controller;

import com.payflow.accounts.dto.HoldResponse;
import com.payflow.accounts.dto.PlaceHoldRequest;
import com.payflow.accounts.mapper.HoldMapper;
import com.payflow.accounts.service.HoldResult;
import com.payflow.accounts.service.HoldService;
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
@RequestMapping("/api/v1")
@Tag(name = "Holds")
public class HoldController {

    private final HoldService holdService;
    private final HoldMapper holdMapper;

    public HoldController(HoldService holdService, HoldMapper holdMapper) {
        this.holdService = holdService;
        this.holdMapper = holdMapper;
    }

    @PostMapping("/accounts/{accountId}/holds")
    @Operation(summary = "Reserve money on an account. Idempotent by 'reference': 201 when created, 200 on replay")
    public ResponseEntity<HoldResponse> place(@PathVariable UUID accountId,
                                              @Valid @RequestBody PlaceHoldRequest request) {
        HoldResult result = holdService.placeHold(accountId, request.amount(), request.reference());
        HoldResponse body = holdMapper.toResponse(result.hold());
        if (!result.created()) {
            return ResponseEntity.ok(body);
        }
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/holds/{id}")
                .buildAndExpand(body.id())
                .toUri();
        return ResponseEntity.created(location).body(body);
    }

    @GetMapping("/holds/{holdId}")
    @Operation(summary = "Get a hold")
    public HoldResponse get(@PathVariable UUID holdId) {
        return holdMapper.toResponse(holdService.get(holdId));
    }

    @PostMapping("/holds/{holdId}/capture")
    @Operation(summary = "Turn the reservation into a real debit (idempotent)")
    public HoldResponse capture(@PathVariable UUID holdId) {
        return holdMapper.toResponse(holdService.capture(holdId));
    }

    @PostMapping("/holds/{holdId}/release")
    @Operation(summary = "Cancel the reservation, money becomes available again (idempotent)")
    public HoldResponse release(@PathVariable UUID holdId) {
        return holdMapper.toResponse(holdService.release(holdId));
    }
}

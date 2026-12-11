package com.payflow.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.payflow.accounts.domain.Account;
import com.payflow.accounts.dto.AccountResponse;
import com.payflow.accounts.dto.CreateAccountRequest;
import com.payflow.accounts.dto.DepositRequest;
import com.payflow.accounts.dto.HoldResponse;
import com.payflow.accounts.dto.PlaceHoldRequest;
import com.payflow.accounts.exception.InsufficientFundsException;
import com.payflow.accounts.service.AccountService;
import com.payflow.accounts.service.HoldService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * End-to-end: real HTTP server, real Flyway migration, real PostgreSQL in Docker.
 * Needs Docker running. Executed by "mvn verify" (Failsafe, because the name ends in IT).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class AccountsApiIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private AccountService accountService;

    @Autowired
    private HoldService holdService;

    private AccountResponse newAccountWithBalance(String balance) {
        ResponseEntity<AccountResponse> created = rest.postForEntity(
                "/api/v1/accounts", new CreateAccountRequest("IT Owner"), AccountResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        ResponseEntity<AccountResponse> deposited = rest.postForEntity(
                "/api/v1/accounts/{id}/deposits", new DepositRequest(new BigDecimal(balance)),
                AccountResponse.class, created.getBody().id());
        assertThat(deposited.getStatusCode()).isEqualTo(HttpStatus.OK);
        return deposited.getBody();
    }

    private AccountResponse fetch(UUID accountId) {
        return rest.getForObject("/api/v1/accounts/{id}", AccountResponse.class, accountId);
    }

    @Test
    @DisplayName("create -> deposit -> hold -> replay -> capture, checking balances at every step")
    void happyPath() {
        AccountResponse account = newAccountWithBalance("100.00");
        assertThat(account.balance()).isEqualByComparingTo("100.00");

        PlaceHoldRequest request = new PlaceHoldRequest(new BigDecimal("40.00"), "it-" + UUID.randomUUID());
        ResponseEntity<HoldResponse> placed = rest.postForEntity(
                "/api/v1/accounts/{id}/holds", request, HoldResponse.class, account.id());
        assertThat(placed.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(placed.getBody().status().name()).isEqualTo("ACTIVE");
        assertThat(placed.getHeaders().getLocation()).isNotNull();

        AccountResponse afterHold = fetch(account.id());
        assertThat(afterHold.balance()).isEqualByComparingTo("100.00");
        assertThat(afterHold.heldAmount()).isEqualByComparingTo("40.00");
        assertThat(afterHold.availableBalance()).isEqualByComparingTo("60.00");

        // Same reference, same data: 200 and the SAME hold, money is not reserved twice.
        ResponseEntity<HoldResponse> replay = rest.postForEntity(
                "/api/v1/accounts/{id}/holds", request, HoldResponse.class, account.id());
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(replay.getBody().id()).isEqualTo(placed.getBody().id());
        assertThat(fetch(account.id()).heldAmount()).isEqualByComparingTo("40.00");

        ResponseEntity<HoldResponse> captured = rest.postForEntity(
                "/api/v1/holds/{id}/capture", null, HoldResponse.class, placed.getBody().id());
        assertThat(captured.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(captured.getBody().status().name()).isEqualTo("CAPTURED");

        AccountResponse afterCapture = fetch(account.id());
        assertThat(afterCapture.balance()).isEqualByComparingTo("60.00");
        assertThat(afterCapture.heldAmount()).isEqualByComparingTo("0.00");

        // Capturing again changes nothing.
        rest.postForEntity("/api/v1/holds/{id}/capture", null, HoldResponse.class, placed.getBody().id());
        assertThat(fetch(account.id()).balance()).isEqualByComparingTo("60.00");
    }

    @Test
    void releaseGivesTheMoneyBackAndBlocksALaterCapture() {
        AccountResponse account = newAccountWithBalance("50.00");
        ResponseEntity<HoldResponse> placed = rest.postForEntity(
                "/api/v1/accounts/{id}/holds",
                new PlaceHoldRequest(new BigDecimal("50.00"), "it-" + UUID.randomUUID()),
                HoldResponse.class, account.id());
        assertThat(fetch(account.id()).availableBalance()).isEqualByComparingTo("0.00");

        ResponseEntity<HoldResponse> released = rest.postForEntity(
                "/api/v1/holds/{id}/release", null, HoldResponse.class, placed.getBody().id());
        assertThat(released.getBody().status().name()).isEqualTo("RELEASED");
        assertThat(fetch(account.id()).availableBalance()).isEqualByComparingTo("50.00");

        ResponseEntity<JsonNode> captureAfterRelease = rest.postForEntity(
                "/api/v1/holds/{id}/capture", null, JsonNode.class, placed.getBody().id());
        assertThat(captureAfterRelease.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(captureAfterRelease.getBody().get("code").asText()).isEqualTo("INVALID_HOLD_STATE");
    }

    @Test
    void holdBeyondAvailableReturns422AndChangesNothing() {
        AccountResponse account = newAccountWithBalance("10.00");

        ResponseEntity<JsonNode> response = rest.postForEntity(
                "/api/v1/accounts/{id}/holds",
                new PlaceHoldRequest(new BigDecimal("10.01"), "it-" + UUID.randomUUID()),
                JsonNode.class, account.id());

        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody().get("code").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(fetch(account.id()).heldAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void sameReferenceWithDifferentAmountReturns409() {
        AccountResponse account = newAccountWithBalance("100.00");
        String reference = "it-" + UUID.randomUUID();
        rest.postForEntity("/api/v1/accounts/{id}/holds",
                new PlaceHoldRequest(new BigDecimal("10.00"), reference), HoldResponse.class, account.id());

        ResponseEntity<JsonNode> conflict = rest.postForEntity("/api/v1/accounts/{id}/holds",
                new PlaceHoldRequest(new BigDecimal("20.00"), reference), JsonNode.class, account.id());

        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().get("code").asText()).isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThat(fetch(account.id()).heldAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void unknownResourcesAndBadInputGetProperErrors() {
        ResponseEntity<JsonNode> missing = rest.getForEntity(
                "/api/v1/accounts/{id}", JsonNode.class, UUID.randomUUID());
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<JsonNode> badId = rest.getForEntity("/api/v1/accounts/not-a-uuid", JsonNode.class);
        assertThat(badId.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<JsonNode> invalid = rest.postForEntity(
                "/api/v1/accounts", new CreateAccountRequest(""), JsonNode.class);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody().get("errors").has("ownerName")).isTrue();
    }

    @Test
    void actuatorHealthIsUp() {
        ResponseEntity<JsonNode> health = rest.getForEntity("/actuator/health", JsonNode.class);

        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody().get("status").asText()).isEqualTo("UP");
    }

    @Test
    @DisplayName("20 simultaneous holds of 10.00 on a 100.00 account: exactly 10 succeed, never oversold")
    void concurrentHoldsNeverOversell() throws Exception {
        Account account = accountService.create("Concurrency Owner");
        UUID accountId = account.getId();
        accountService.deposit(accountId, new BigDecimal("100.00"));

        int threads = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            String reference = "concurrent-" + UUID.randomUUID();
            Callable<Boolean> attempt = () -> {
                startSignal.await(); // all threads wait here, then fire together
                try {
                    holdService.placeHold(accountId, new BigDecimal("10.00"), reference);
                    return true;
                } catch (InsufficientFundsException e) {
                    return false;
                }
            };
            results.add(executor.submit(attempt));
        }
        startSignal.countDown();

        int succeeded = 0;
        try {
            for (Future<Boolean> result : results) {
                if (result.get(60, TimeUnit.SECONDS)) {
                    succeeded++;
                }
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(succeeded).isEqualTo(10);
        Account reloaded = accountService.get(accountId);
        assertThat(reloaded.getBalance()).isEqualByComparingTo("100.00");
        assertThat(reloaded.getHeldAmount()).isEqualByComparingTo("100.00");
        assertThat(reloaded.getAvailableBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("the same reference fired by 10 threads at once creates exactly one hold")
    void concurrentReplaysOfTheSameReferenceReserveOnce() throws Exception {
        Account account = accountService.create("Replay Owner");
        UUID accountId = account.getId();
        accountService.deposit(accountId, new BigDecimal("100.00"));
        String reference = "same-" + UUID.randomUUID();

        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<UUID>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<UUID> attempt = () -> {
                startSignal.await();
                return holdService.placeHold(accountId, new BigDecimal("30.00"), reference).hold().getId();
            };
            results.add(executor.submit(attempt));
        }
        startSignal.countDown();

        List<UUID> holdIds = new ArrayList<>();
        try {
            for (Future<UUID> result : results) {
                holdIds.add(result.get(60, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(holdIds).doesNotContainNull().containsOnly(holdIds.get(0));
        assertThat(accountService.get(accountId).getHeldAmount()).isEqualByComparingTo("30.00");
    }
}

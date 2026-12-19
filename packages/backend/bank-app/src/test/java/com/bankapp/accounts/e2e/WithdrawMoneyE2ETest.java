package com.bankapp.accounts.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import com.bankapp.AbstractE2ETest;
import com.bankapp.auth.api.dto.AuthResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.bankapp.accounts.api.dto.AccountResponse;

public class WithdrawMoneyE2ETest extends AbstractE2ETest {

    private AuthResponse session;

    @BeforeEach
    void registerCustomer() {
        session = registerNewUser();
    }

    private AccountResponse openAccount() {
        return client
            .post()
            .uri("/api/accounts")
            .header("Authorization", bearer(session))
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                Map.of(
                    "type",
                    "CHECKING",
                    "currencyCode",
                    "USD"
                )
            )
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();
    }

    private AccountResponse fundedAccount(String amount) {
        AccountResponse account = openAccount();

        return client
            .post()
            .uri("/api/accounts/" + account.id() + "/deposit")
            .header("Authorization", bearer(session))
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("amount", new BigDecimal(amount), "currencyCode", "USD"))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();
    }

    private RestTestClient.ResponseSpec withdraw(
        UUID accountId,
        String amount,
        String currencyCode
    ) {
        return client
            .post()
            .uri("/api/accounts/" + accountId + "/withdraw")
            .header("Authorization", bearer(session))
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                Map.of(
                    "amount",
                    new BigDecimal(amount),
                    "currencyCode",
                    currencyCode
                )
            )
            .exchange();
    }

    @Test
    void returns409WhenBalanceIsInsufficient() {
        // arrange — an account holding 50.00
        AccountResponse account = fundedAccount("50.00");

        // act + assert — asking for 100.00 is refused
        withdraw(account.id(), "100.00", "USD").expectStatus().isEqualTo(409);

        // and the money is still there
        AccountResponse after = client
            .get()
            .uri("/api/accounts/" + account.id())
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();

        assertThat(after).isNotNull();
        assertThat(after.balance()).isEqualByComparingTo(new BigDecimal("50.00"));
    }

    @Test
    void returns200WhenBalanceIsEnough() {
        AccountResponse account = fundedAccount("50.00");

        withdraw(account.id(), "20.00", "USD").expectStatus().isOk();

        AccountResponse after = client
            .get()
            .uri("/api/accounts/" + account.id())
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();

        assertThat(after).isNotNull();
        assertThat(after.balance()).isEqualByComparingTo(new BigDecimal("30.00"));
    }

    @Test
    void returns409WhenWithdrawFromClosed() {
        // arrange — a CLOSED account (close requires a zero balance,
        // so this one is never funded)
        AccountResponse account = openAccount();
        client
            .post()
            .uri("/api/accounts/" + account.id() + "/close")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk();

        // act + assert — status is checked before funds, so this is
        // 409 for being CLOSED, not for being empty
        withdraw(account.id(), "20.00", "USD").expectStatus().isEqualTo(409);
    }

    @Test
    void returns409WhenWithdrawFromFrozen() {
        AccountResponse account = openAccount();
        client
            .post()
            .uri("/api/accounts/" + account.id() + "/freeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk();

        withdraw(account.id(), "20.00", "USD").expectStatus().isEqualTo(409);
    }

    @Test
    void returns400WhenWithdrawalAmountIsNonPositive() {
        AccountResponse account = fundedAccount("50.00");

        withdraw(account.id(), "-20.00", "USD").expectStatus().isBadRequest();
        withdraw(account.id(), "0.00", "USD").expectStatus().isBadRequest();
    }

    @Test
    void returns400WhenWithdrawalCurrencyDoesntMatch() {
        AccountResponse account = fundedAccount("50.00");

        withdraw(account.id(), "20.00", "RUB").expectStatus().isBadRequest();
    }

    @Test
    void returns404ForUnknownAccount() {
        withdraw(UUID.randomUUID(), "20.00", "USD").expectStatus().isNotFound();
    }
}

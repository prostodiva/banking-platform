package com.bankapp.accounts.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import com.bankapp.AbstractE2ETest;
import com.bankapp.auth.api.dto.AuthResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.bankapp.accounts.api.dto.AccountResponse;

public class CloseAccountE2ETest extends AbstractE2ETest {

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

    @Test
    void closesActiveAccount() {
        // arrange — an ACTIVE account
        AccountResponse created = openAccount();

        // act + assert
        AccountResponse closed = client
            .post()
            .uri("/api/accounts/" + created.id() + "/close")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();

        assertThat(closed).isNotNull();
        assertThat(closed.status()).isEqualTo("CLOSED");
    }

    @Test
    void closesFrozenAccount() {
        // arrange — a FROZEN account
        AccountResponse created = openAccount();
        client
            .post()
            .uri("/api/accounts/" + created.id() + "/freeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk();

        // act + assert — FROZEN is a legal source state for close
        AccountResponse closed = client
            .post()
            .uri("/api/accounts/" + created.id() + "/close")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();

        assertThat(closed).isNotNull();
        assertThat(closed.status()).isEqualTo("CLOSED");
    }

    @Test
    void returns404ForUnknownAccount() {
        client
            .post()
            .uri("/api/accounts/" + UUID.randomUUID() + "/close")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void returns409WhenAccountIsAlreadyClosed() {
        // arrange — an account that is already CLOSED
        AccountResponse account = openAccount();
        client
            .post()
            .uri("/api/accounts/" + account.id() + "/close")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk();

        // act + assert — a second close is refused
        client
            .post()
            .uri("/api/accounts/" + account.id() + "/close")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isEqualTo(409);
    }
}

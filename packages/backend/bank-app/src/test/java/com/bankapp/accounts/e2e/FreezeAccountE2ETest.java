package com.bankapp.accounts.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.bankapp.accounts.api.dto.AccountResponse;
import java.util.Map;
import java.util.UUID;
import com.bankapp.AbstractE2ETest;
import com.bankapp.auth.api.dto.AuthResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class FreezeAccountE2ETest extends AbstractE2ETest {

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
    void freezesActiveAccount() {
        // arrange — an ACTIVE account
        AccountResponse created = openAccount();

        // act + assert
        AccountResponse frozen = client
            .post()
            .uri("/api/accounts/" + created.id() + "/freeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();

        assertThat(frozen).isNotNull();
        assertThat(frozen.status()).isEqualTo("FROZEN");
    }

    @Test
    void returns404ForUnknownAccount() {
        client
            .post()
            .uri("/api/accounts/" + UUID.randomUUID() + "/freeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void returns409WhenAccountIsAlreadyFrozen() {
        // arrange — an account that is already FROZEN
        AccountResponse account = openAccount();
        client
            .post()
            .uri("/api/accounts/" + account.id() + "/freeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk();

        // act + assert — a second freeze is refused
        client
            .post()
            .uri("/api/accounts/" + account.id() + "/freeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isEqualTo(409);
    }
}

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

class UnfreezeAccountE2ETest extends AbstractE2ETest {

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

    private AccountResponse frozenAccount() {
        AccountResponse account = openAccount();

        return client
            .post()
            .uri("/api/accounts/" + account.id() + "/freeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();
    }

    @Test
    void unfreezeFrozenAccount() {
        //arrange a frozen account
        AccountResponse frozen = frozenAccount();

        //act + assert
        AccountResponse unfrozen = client
            .post()
            .uri("/api/accounts/" + frozen.id() + "/unfreeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .returnResult()
            .getResponseBody();

        assertThat(unfrozen).isNotNull();
        assertThat(unfrozen.status()).isEqualTo("ACTIVE");
    }

    @Test
    void returns404ForUnknownAccount() {
        client
            .post()
            .uri("/api/accounts/" + UUID.randomUUID() + "/unfreeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void returns409WhenAccountIsNotFrozen() {
        // arrange — an ACTIVE account
        AccountResponse account = openAccount();

        // act + assert
        client
            .post()
            .uri("/api/accounts/" + account.id() + "/unfreeze")
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isEqualTo(409);
    }
}

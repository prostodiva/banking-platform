package com.bankapp.accounts.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.bankapp.AbstractE2ETest;
import com.bankapp.accounts.api.dto.AccountResponse;
import com.bankapp.auth.api.dto.AuthResponse;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class OpenAccountE2ETest extends AbstractE2ETest {

    @Test
    void opensAccountAndReadsItBack() {
        AuthResponse session = registerNewUser();

        var result = client
            .post()
            .uri("/api/accounts")
            .header("Authorization", bearer(session))
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("type", "CHECKING", "currencyCode", "USD"))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectHeader()
            .exists("Location")
            .expectBody(AccountResponse.class)
            .returnResult();

        AccountResponse created = result.getResponseBody();
        String location = result.getResponseHeaders().getFirst("Location");

        assertThat(created).isNotNull();
        assertThat(created.status()).isEqualTo("ACTIVE");
        assertThat(created.balance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(created.accountNumber()).hasSize(10);
        assertThat(location).isEqualTo("/api/accounts/" + created.id());

        client
            .get()
            .uri(location)
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(AccountResponse.class)
            .isEqualTo(created);
    }

    @Test
    void rejectsRequestWithMissingFields() {
        AuthResponse session = registerNewUser();

        client
            .post()
            .uri("/api/accounts")
            .header("Authorization", bearer(session))
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("type", "CHECKING"))
            .exchange()
            .expectStatus()
            .isBadRequest()
            // The status alone does not prove GlobalExceptionHandler ran: Boot's
            // ProblemDetailsExceptionHandler answers 400 too. Naming the offending
            // fields is the behaviour worth pinning.
            .expectBody()
            .jsonPath("$.title")
            .isEqualTo("Validation failed")
            .jsonPath("$.detail")
            .value(detail -> assertThat((String) detail).contains("currencyCode"));
    }

    @Test
    void returns404ForUnknownAccount() {
        AuthResponse session = registerNewUser();

        client
            .get()
            .uri("/api/accounts/" + UUID.randomUUID())
            .header("Authorization", bearer(session))
            .exchange()
            .expectStatus()
            .isNotFound();
    }
}

package com.bankapp;

import java.security.KeyPairGenerator;
import java.util.Base64;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.bankapp.auth.api.dto.AuthResponse;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
/**
 * Base for every end-to-end test. Exists because the JWT signing key has no
 * default (ADR-004 decision 2) and the context will not start without one — so
 * each test run mints a throwaway keypair in memory. Nothing to commit, nothing
 * to rotate, nothing that outlives the JVM.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@AutoConfigureRestTestClient
public abstract class AbstractE2ETest {

    private static final String PRIVATE_KEY = generatePrivateKey();

    @DynamicPropertySource
    static void authProperties(DynamicPropertyRegistry registry) {
        registry.add("bankapp.auth.private-key", () -> PRIVATE_KEY);
    }

    @Autowired
    protected RestTestClient client;

    protected AuthResponse registerNewUser() {
        return client
            .post()
            .uri("/api/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of(
                "email", "user-" + UUID.randomUUID() + "@example.com",
                "fullName", "Test User",
                "password", "correct horse battery"
            ))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(AuthResponse.class)
            .returnResult()
            .getResponseBody();
    }

    protected static String bearer(AuthResponse session) {
        return "Bearer " + session.accessToken();
    }

    protected static UUID userId(AuthResponse session) {
        String payload = session.accessToken().split("\\.")[1];
        String json = new String(Base64.getUrlDecoder().decode(payload));
        return UUID.fromString(
            json.replaceAll(".*\"sub\"\\s*:\\s*\"([^\"]+)\".*", "$1")
        );
    }

    private static String generatePrivateKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return Base64.getEncoder()
                .encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException("could not generate a test signing key", e);
        }
    }
}

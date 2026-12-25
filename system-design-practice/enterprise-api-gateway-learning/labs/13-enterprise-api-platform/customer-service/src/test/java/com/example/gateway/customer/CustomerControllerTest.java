package com.example.gateway.customer;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerControllerTest extends DatabaseTest {

    @Test
    void returnsOnlyTheOwnProfile() {
        assertThat(mvc.get().uri("/customers/me").header("Authorization", bearer(TestTokens.ALICE, "customer")))
                .hasStatusOk().bodyJson().extractingPath("$.email").isEqualTo("alice@example.com");
        assertThat(mvc.get().uri("/customers/me").header("Authorization", bearer("somebody-else", "customer")))
                .hasStatus(404);
    }

    @Test
    void rejectsMissingTokensAndWrongRoles() {
        assertThat(mvc.get().uri("/customers/me")).hasStatus(401)
                .bodyJson().extractingPath("$.correlationId").isNotNull();
        assertThat(mvc.get().uri("/customers/me").header("Authorization", bearer(TestTokens.ALICE, "merchant")))
                .hasStatus(403);
    }
}

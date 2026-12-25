package com.example.gateway.advanced;

import org.junit.jupiter.api.Test;

import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("secureheaders")
class SecureHeadersTests extends UpstreamTest {

    @Test
    void addsSecurityHeaders() {
        client.get().uri("/get").exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
            .expectHeader().valueEquals("Permissions-Policy", "geolocation=(\"https://example.net\")")
            .expectHeader().doesNotExist("X-Frame-Options");
    }

}

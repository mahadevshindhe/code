package com.example.reactivecommerce.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

class JwtConfigurationTest {

    @Test
    void refusesToStartWithoutKeysUnlessEphemeralKeysAreExplicitlyAllowed() {
        AuthProperties noKeys = properties(false);
        assertThatIllegalStateException()
                .isThrownBy(() -> new JwtConfiguration().jwtSigningKey(noKeys))
                .withMessageContaining("auth.jwt.private-key-location");
    }

    @Test
    void ephemeralKeyIsRsa2048WithAThumbprintKeyId() throws Exception {
        var key = new JwtConfiguration().jwtSigningKey(properties(true));
        assertThat(key.size()).isEqualTo(2048);
        assertThat(key.getKeyID()).isEqualTo(key.computeThumbprint().toString());
    }

    private static AuthProperties properties(boolean ephemeral) {
        return new AuthProperties("test", Duration.ofMinutes(15), new AuthProperties.Jwt(null, null, ephemeral),
                new AuthProperties.BootstrapAdmin(null, null), List.of());
    }
}

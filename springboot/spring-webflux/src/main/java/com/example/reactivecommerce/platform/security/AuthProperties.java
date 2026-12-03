package com.example.reactivecommerce.platform.security;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;

/**
 * @param issuer          {@code iss} claim, written by the issuer and required by the resource server
 * @param accessTokenTtl  short-lived on purpose: a JWT cannot be revoked before it expires
 * @param jwt             signing keys
 * @param bootstrapAdmin  first admin account, created at startup if both values are set (from env vars only)
 * @param corsAllowedOrigins browser origins allowed to call /api/**; empty means no cross-origin access
 */
@ConfigurationProperties("auth")
public record AuthProperties(@DefaultValue("reactive-commerce") String issuer,
                             @DefaultValue("15m") Duration accessTokenTtl,
                             @DefaultValue Jwt jwt,
                             @DefaultValue BootstrapAdmin bootstrapAdmin,
                             @DefaultValue List<String> corsAllowedOrigins) {

    /**
     * PEM key locations. Spring resource syntax, so prod can use {@code file:/run/secrets/jwt.key} or
     * {@code base64:<PEM in base64>} straight from an environment variable. {@code generateEphemeralKey}
     * creates a throw-away key pair at startup (dev and test only: tokens die with the process and
     * cannot be shared between instances).
     */
    public record Jwt(Resource privateKeyLocation, Resource publicKeyLocation,
                      @DefaultValue("false") boolean generateEphemeralKey) {
    }

    public record BootstrapAdmin(String username, String password) {
    }
}

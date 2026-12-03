package com.example.reactivecommerce.platform.security;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Signs access tokens. Pure CPU work (one RSA signature, well under a millisecond), safe on the event loop. */
@Component
public class JwtTokenIssuer {

    public static final String ROLES_CLAIM = "roles";
    public static final String CUSTOMER_ID_CLAIM = "customer_id";
    public static final String USERNAME_CLAIM = "preferred_username";

    public record AccessToken(String accessToken, String tokenType, long expiresIn) {
    }

    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final Clock clock;

    public JwtTokenIssuer(JwtEncoder encoder, AuthProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    /** @param customerId null for accounts that are not customers (admins) */
    public AccessToken issue(UUID userId, String username, Collection<Role> roles, UUID customerId) {
        Instant now = clock.instant();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(USERNAME_CLAIM, username)
                .claim(ROLES_CLAIM, roles.stream().map(Role::name).sorted().toList());
        if (customerId != null) {
            claims.claim(CUSTOMER_ID_CLAIM, customerId.toString());
        }
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build()))
                .getTokenValue();
        return new AccessToken(token, "Bearer", properties.accessTokenTtl().toSeconds());
    }
}

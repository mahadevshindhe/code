package com.example.gateway.customer;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;

/** Stands in for Keycloak: signs tokens with a key whose public half is served by WireMock. */
final class TestTokens {

    static final String ISSUER = "http://localhost:8180/realms/gateway-lab";
    static final String ALICE = "11111111-1111-4111-8111-111111111111";
    static final String BOB = "22222222-2222-4222-8222-222222222222";
    static final String CAROL = "33333333-3333-4333-8333-333333333333";

    private static final RSAKey KEY = generate();

    private TestTokens() {
    }

    static void serveKeys(WireMockServer server) {
        server.stubFor(get("/certs").willReturn(okJson(new JWKSet(KEY.toPublicJWK()).toString())));
    }

    static String token(String subject, String... roles) {
        return token(subject, "meridian-api", Instant.now().plusSeconds(300), roles);
    }

    static String token(String subject, String audience, Instant expiry, String... roles) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID()).build(),
                    new JWTClaimsSet.Builder().issuer(ISSUER).subject(subject).audience(audience)
                            .issueTime(Date.from(expiry.minusSeconds(300))).expirationTime(Date.from(expiry))
                            .claim("realm_access", Map.of("roles", List.of(roles))).build());
            jwt.sign(new RSASSASigner(KEY));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey generate() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}

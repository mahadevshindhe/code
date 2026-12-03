package com.example.reactivecommerce.platform.security;

import java.io.IOException;
import java.io.InputStream;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

/**
 * The application is both token issuer and resource server, so the same RSA key pair signs
 * (private key) and verifies (public key). RS256 rather than HS256: a service that only verifies
 * tokens needs only the public key, which is the step to splitting out an auth service later.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthProperties.class)
class JwtConfiguration {

    private static final Logger log = LoggerFactory.getLogger(JwtConfiguration.class);

    @Bean
    RSAKey jwtSigningKey(AuthProperties properties) throws IOException, JOSEException {
        AuthProperties.Jwt jwt = properties.jwt();
        if (jwt.privateKeyLocation() != null && jwt.publicKeyLocation() != null) {
            RSAPrivateKey privateKey = read(jwt.privateKeyLocation(), true);
            RSAPublicKey publicKey = read(jwt.publicKeyLocation(), false);
            return new RSAKey.Builder(publicKey).privateKey(privateKey).keyIDFromThumbprint().build();
        }
        if (!jwt.generateEphemeralKey()) {
            // Fail fast: never fall back to a generated key silently in an environment that expected real keys
            throw new IllegalStateException("No JWT signing key: set auth.jwt.private-key-location and "
                    + "auth.jwt.public-key-location (or auth.jwt.generate-ephemeral-key=true for dev/test)");
        }
        log.warn("Using an EPHEMERAL JWT signing key: tokens become invalid on restart. Dev/test only.");
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var pair = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey(pair.getPrivate())
                    .keyIDFromThumbprint().build();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwtSigningKey)));
    }

    /** Checks signature, exp/nbf (60 s clock skew) and iss. Spring Boot backs off its own decoder when this bean exists. */
    @Bean
    ReactiveJwtDecoder jwtDecoder(RSAKey jwtSigningKey, AuthProperties properties) throws JOSEException {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withPublicKey(jwtSigningKey.toRSAPublicKey()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }

    @SuppressWarnings("unchecked")
    private static <K> K read(Resource location, boolean privateKey) throws IOException {
        try (InputStream in = location.getInputStream()) {
            return (K) (privateKey ? RsaKeyConverters.pkcs8().convert(in) : RsaKeyConverters.x509().convert(in));
        }
    }
}

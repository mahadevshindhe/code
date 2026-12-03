package com.example.reactivecommerce.auth.application;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.example.reactivecommerce.platform.security.AuthProperties;

/**
 * Creates the first admin from {@code AUTH_BOOTSTRAP_ADMIN_USERNAME} / {@code _PASSWORD} environment
 * variables. Without them nothing happens: no default credentials exist anywhere in the code.
 */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AuthService auth;
    private final AuthProperties properties;

    AdminBootstrap(AuthService auth, AuthProperties properties) {
        this.auth = auth;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        var admin = properties.bootstrapAdmin();
        if (!StringUtils.hasText(admin.username()) || !StringUtils.hasText(admin.password())) {
            return;
        }
        // block() is acceptable here: a startup runner on the main thread, not a request path or an event loop
        Boolean created = auth.bootstrapAdmin(admin.username(), admin.password()).block(Duration.ofSeconds(30));
        log.info(Boolean.TRUE.equals(created) ? "Bootstrap admin '{}' created" : "Admin exists; bootstrap of '{}' skipped",
                admin.username());
    }
}

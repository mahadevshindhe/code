package com.architect.orm.lab08;

import java.util.Map;
import java.util.function.Supplier;
import org.hibernate.cfg.MultiTenancySettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

/** Tells Hibernate which tenant the current thread works for. A web app would set it from a verified token. */
@Component
public class TenantContext implements CurrentTenantIdentifierResolver<String>, HibernatePropertiesCustomizer {

    /** Matches no rows on read, and the database rejects it on write. */
    static final String NO_TENANT = "__none__";

    private final ThreadLocal<String> current = ThreadLocal.withInitial(() -> NO_TENANT);

    /** The tenant must be set before the transaction starts, because the session captures it on opening. */
    public <T> T callAs(String tenant, Supplier<T> action) {
        String previous = current.get();
        current.set(tenant);
        try {
            return action.get();
        } finally {
            current.set(previous);
        }
    }

    @Override
    public String resolveCurrentTenantIdentifier() {
        return current.get();
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }

    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}

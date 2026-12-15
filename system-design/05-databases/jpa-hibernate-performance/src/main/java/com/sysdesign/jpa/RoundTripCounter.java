package com.sysdesign.jpa;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Wraps a DataSource and counts statement executions, i.e. database round trips. A JDBC batch is
 * one round trip however many rows it carries. In production, datasource-proxy or p6spy do this
 * (and Hypersistence Utils can assert counts in tests).
 */
public final class RoundTripCounter {

    private static final Set<String> EXECUTE = Set.of(
            "execute", "executeQuery", "executeUpdate", "executeLargeUpdate", "executeBatch", "executeLargeBatch");

    private final AtomicLong roundTrips = new AtomicLong();

    public DataSource wrap(DataSource dataSource) {
        return proxy(DataSource.class, dataSource);
    }

    public long get() {
        return roundTrips.get();
    }

    public void reset() {
        roundTrips.set(0);
    }

    @SuppressWarnings("unchecked")
    private <T> T proxy(Class<T> type, T target) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, method, args) -> {
            Object result;
            try {
                result = method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            if (EXECUTE.contains(method.getName())) {
                roundTrips.incrementAndGet();
            }
            Class<?> rt = method.getReturnType();
            if (result == null) {
                return null;
            } else if (rt == Connection.class) {
                return proxy(Connection.class, (Connection) result);
            } else if (rt == CallableStatement.class) {
                return proxy(CallableStatement.class, (CallableStatement) result);
            } else if (rt == PreparedStatement.class) {
                return proxy(PreparedStatement.class, (PreparedStatement) result);
            } else if (rt == Statement.class) {
                return proxy(Statement.class, (Statement) result);
            }
            return result;
        });
    }
}

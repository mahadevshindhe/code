package com.example.reactivecommerce.platform.persistence;

import io.r2dbc.spi.R2dbcException;

/**
 * Inspects the SQLSTATE of an R2DBC failure (Spring wraps it in a DataAccessException). Adapters
 * use it to turn constraint violations into domain errors. The constraint stays the source of
 * truth, and the API still returns a precise 404/409/422 instead of a generic conflict.
 */
public final class SqlStates {

    public static final String UNIQUE_VIOLATION = "23505";
    public static final String FOREIGN_KEY_VIOLATION = "23503";
    public static final String CHECK_VIOLATION = "23514";

    private SqlStates() {
    }

    public static boolean is(Throwable error, String sqlState) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof R2dbcException r2dbc && sqlState.equals(r2dbc.getSqlState())) {
                return true;
            }
        }
        return false;
    }
}

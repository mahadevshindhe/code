package com.architect.jpms.api;

import com.architect.jpms.internal.LedgerEngine;

public class LedgerService {
    private final LedgerEngine engine = new LedgerEngine();

    public String recordEntry(String accountId, long delta) {
        return engine.commit(accountId, delta);
    }
}

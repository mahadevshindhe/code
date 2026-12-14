package com.architect.jpms.internal;

public class LedgerEngine {
    public String commit(String accountId, long delta) {
        return "COMMITTED[" + accountId + ":" + delta + "]";
    }
}

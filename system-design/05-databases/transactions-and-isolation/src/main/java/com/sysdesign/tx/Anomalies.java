package com.sysdesign.tx;

import com.sysdesign.tx.MvccStore.Isolation;
import com.sysdesign.tx.MvccStore.SerializationFailure;
import com.sysdesign.tx.MvccStore.Tx;

/** The classic anomalies, each as a fixed interleaving of two transactions, run at a given isolation level. */
public final class Anomalies {

    private Anomalies() {
    }

    /** T1 reads a balance twice; T2 changes it in between. Returns the two values T1 saw. */
    public static String[] nonRepeatableRead(Isolation level) {
        MvccStore db = new MvccStore();
        db.put("balance", "100");
        Tx t1 = db.begin(level);
        String first = t1.get("balance");
        Tx t2 = db.begin(level);
        t2.put("balance", "50");
        t2.commit();
        String second = t1.get("balance");
        t1.commit();
        return new String[]{first, second};
    }

    /** Two deposits of 10 read the same balance and write it back. Returns the final balance, or the error. */
    public static String lostUpdate(Isolation level) {
        MvccStore db = new MvccStore();
        db.put("balance", "100");
        Tx t1 = db.begin(level);
        Tx t2 = db.begin(level);
        long b1 = Long.parseLong(t1.get("balance"));
        long b2 = Long.parseLong(t2.get("balance"));
        t1.put("balance", String.valueOf(b1 + 10));
        t1.commit();
        t2.put("balance", String.valueOf(b2 + 10));
        try {
            t2.commit();
        } catch (SerializationFailure e) {
            return "T2 aborted (" + e.getMessage() + "); balance " + db.latest("balance") + ", retry T2 -> 120";
        }
        return "balance " + db.latest("balance") + " (expected 120)";
    }

    /**
     * Write skew: the rule is "at least one doctor on call". Alice and Bob both check that two are on
     * call and each takes themself off. They write different rows, so no write-write conflict exists.
     * Returns how many doctors are on call at the end, or the error.
     */
    public static String writeSkew(Isolation level) {
        MvccStore db = new MvccStore();
        db.put("oncall:alice", "true");
        db.put("oncall:bob", "true");
        Tx alice = db.begin(level);
        Tx bob = db.begin(level);
        if (onCall(alice) >= 2) {
            alice.put("oncall:alice", "false");
        }
        if (onCall(bob) >= 2) {
            bob.put("oncall:bob", "false");
        }
        alice.commit();
        try {
            bob.commit();
        } catch (SerializationFailure e) {
            return "Bob aborted (" + e.getMessage() + "); on call: " + onCall(db.begin(Isolation.READ_COMMITTED));
        }
        return "on call: " + onCall(db.begin(Isolation.READ_COMMITTED)) + " (rule needs at least 1)";
    }

    private static int onCall(Tx tx) {
        return ("true".equals(tx.get("oncall:alice")) ? 1 : 0) + ("true".equals(tx.get("oncall:bob")) ? 1 : 0);
    }
}

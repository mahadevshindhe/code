package com.sysdesign.consistency.session;

import com.sysdesign.consistency.session.ReplicatedLog.Read;

import java.util.Optional;
import java.util.function.IntSupplier;

/**
 * A client that gives one user session guarantees over eventually consistent replicas.
 * <p>
 * It remembers the highest log position it has written or read (a "session token"; in a web app,
 * a cookie or header). A replica may serve a read only if it has applied at least that position;
 * otherwise the read goes to the leader. That gives:
 * <ul>
 *   <li><b>read-your-writes</b>: you never miss your own write</li>
 *   <li><b>monotonic reads</b>: you never see data go back in time</li>
 * </ul>
 * MongoDB causal consistency sessions and Azure Cosmos DB "Session" consistency work this way.
 */
public class SessionClient {

    private final ReplicatedLog db;
    private final IntSupplier replicaPicker;
    private final boolean sessionGuarantees;
    private long minPosition;

    /**
     * @param replicaPicker which replica the load balancer sends the next read to
     * @param sessionGuarantees false = plain eventual consistency, for comparison
     */
    public SessionClient(ReplicatedLog db, IntSupplier replicaPicker, boolean sessionGuarantees) {
        this.db = db;
        this.replicaPicker = replicaPicker;
        this.sessionGuarantees = sessionGuarantees;
    }

    public void write(String key, String value) {
        minPosition = Math.max(minPosition, db.write(key, value));
    }

    public Read read(String key) {
        int replica = replicaPicker.getAsInt();
        Read r = sessionGuarantees && db.appliedIndex(replica) < minPosition
                ? db.readLeader(key)
                : db.readReplica(replica, key);
        minPosition = Math.max(minPosition, r.position());
        return r;
    }

    public Optional<String> readValue(String key) {
        return read(key).value();
    }
}

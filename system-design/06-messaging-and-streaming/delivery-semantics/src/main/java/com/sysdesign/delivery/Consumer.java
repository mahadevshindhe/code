package com.sysdesign.delivery;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A consumer that charges a card per message. What it guarantees depends on the order of "process"
 * and "commit offset", and on whether it dedups. A crash is injected after processing message
 * {@code crashAt} (or before, depending on the order) and the consumer restarts from the committed offset.
 */
public final class Consumer {

    public enum Strategy {
        /** Commit, then process. A crash between them skips the message: at-most-once. */
        COMMIT_THEN_PROCESS,
        /** Process, then commit. A crash between them reprocesses the message: at-least-once. */
        PROCESS_THEN_COMMIT,
        /** At-least-once delivery + a dedup check stored with the side effect: effectively-once. */
        IDEMPOTENT
    }

    private final Broker broker;
    private final Strategy strategy;
    /** The side effects (card charges). In IDEMPOTENT mode, written together with processedIds. */
    private final List<String> charges = new ArrayList<>();
    private final Set<String> processedIds = new HashSet<>();

    public Consumer(Broker broker, Strategy strategy) {
        this.broker = broker;
        this.strategy = strategy;
    }

    /** Consumes the whole log, crashing once at index {@code crashAt} (-1 = never), then restarting. */
    public List<String> run(int crashAt) {
        boolean crashed = false;
        long offset = broker.committedOffset();
        while (offset < broker.log().size()) {
            Broker.Message m = broker.log().get((int) offset);
            boolean crashNow = !crashed && offset == crashAt;
            if (strategy == Strategy.COMMIT_THEN_PROCESS) {
                broker.commit(offset + 1);
                if (crashNow) {
                    crashed = true;
                    offset = broker.committedOffset(); // restart
                    continue;
                }
                process(m);
            } else {
                process(m);
                if (crashNow) {
                    crashed = true;
                    offset = broker.committedOffset(); // restart from the last commit
                    continue;
                }
                broker.commit(offset + 1);
            }
            offset = broker.committedOffset();
        }
        return charges;
    }

    private void process(Broker.Message m) {
        String messageId = m.producerId() + "-" + m.seq(); // a business key (payment id) works too
        if (strategy == Strategy.IDEMPOTENT && !processedIds.add(messageId)) {
            return; // already applied: skip the side effect
        }
        charges.add(m.payload());
    }
}

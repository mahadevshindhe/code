package com.sysdesign.delivery;

/**
 * A producer sending over an unreliable network. A request can be lost on the way in (the broker never
 * sees it) or the ack can be lost on the way back (the broker stored it, the producer can't know).
 * Only retrying covers the first case; retrying in the second case is what creates duplicates.
 */
public final class Producer {

    public enum Fault { NONE, REQUEST_LOST, ACK_LOST }

    private final String id;
    private final Broker broker;
    private final int maxRetries;
    private long nextSeq;

    public Producer(String id, Broker broker, int maxRetries) {
        this.id = id;
        this.broker = broker;
        this.maxRetries = maxRetries;
    }

    /** Sends one message; {@code firstAttemptFault} happens on attempt 1 only. Returns whether it was acked. */
    public boolean send(String payload, Fault firstAttemptFault) {
        long seq = nextSeq++; // the same sequence number is reused for every retry of this message
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            Fault fault = attempt == 0 ? firstAttemptFault : Fault.NONE;
            if (fault == Fault.REQUEST_LOST) {
                continue; // timed out, retry
            }
            broker.append(id, seq, payload);
            if (fault == Fault.ACK_LOST) {
                continue; // stored, but we time out and retry anyway
            }
            return true;
        }
        return false;
    }
}

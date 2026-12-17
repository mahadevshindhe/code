package com.sysdesign.delivery;

import com.sysdesign.delivery.Consumer.Strategy;
import com.sysdesign.delivery.Producer.Fault;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeliveryTest {

    @Test
    void noRetriesLosesAMessageWhoseRequestWasLost() {
        Broker b = new Broker(false);
        assertFalse(new Producer("p", b, 0).send("x", Fault.REQUEST_LOST));
        assertTrue(b.log().isEmpty());
    }

    @Test
    void retriesAfterALostAckDuplicateWithoutIdempotence() {
        Broker b = new Broker(false);
        assertTrue(new Producer("p", b, 3).send("x", Fault.ACK_LOST));
        assertEquals(2, b.log().size());
    }

    @Test
    void idempotentBrokerDropsTheRetriedDuplicate() {
        Broker b = new Broker(true);
        Producer p = new Producer("p", b, 3);
        assertTrue(p.send("x", Fault.ACK_LOST));
        assertTrue(p.send("y", Fault.NONE));
        assertEquals(List.of("x", "y"), b.log().stream().map(Broker.Message::payload).toList());
    }

    private static List<String> consume(Strategy s, int crashAt) {
        Broker b = new Broker(true);
        Producer p = new Producer("p", b, 3);
        p.send("A", Fault.NONE);
        p.send("B", Fault.NONE);
        p.send("C", Fault.NONE);
        return new Consumer(b, s).run(crashAt);
    }

    @Test
    void commitBeforeProcessingLosesTheMessageInFlightAtTheCrash() {
        assertEquals(List.of("A", "C"), consume(Strategy.COMMIT_THEN_PROCESS, 1));
    }

    @Test
    void processBeforeCommitReprocessesTheMessageInFlightAtTheCrash() {
        assertEquals(List.of("A", "B", "B", "C"), consume(Strategy.PROCESS_THEN_COMMIT, 1));
    }

    @Test
    void idempotentConsumerAppliesEachMessageOnce() {
        assertEquals(List.of("A", "B", "C"), consume(Strategy.IDEMPOTENT, 1));
    }

    @Test
    void withoutACrashEveryStrategyProcessesEachMessageOnce() {
        for (Strategy s : Strategy.values()) {
            assertEquals(List.of("A", "B", "C"), consume(s, -1), s.name());
        }
    }
}

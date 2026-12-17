package com.sysdesign.delivery;

import com.sysdesign.delivery.Consumer.Strategy;
import com.sysdesign.delivery.Producer.Fault;

/** Runs every delivery-semantics scenario in order. */
public class DeliveryDemo {

    public static void main(String[] args) {
        producerSide();
        consumerSide();
    }

    static void producerSide() {
        header("1. Producer side: what reaches the log when the network fails once");
        System.out.printf("%-32s %-18s %-18s%n", "producer", "request lost", "ack lost");
        row("retries=0 (at-most-once)", false, 0);
        row("retries=3 (at-least-once)", false, 3);
        row("retries=3 + idempotent broker", true, 3);
    }

    private static void row(String label, boolean idempotent, int retries) {
        String[] cells = new String[2];
        Fault[] faults = {Fault.REQUEST_LOST, Fault.ACK_LOST};
        for (int i = 0; i < 2; i++) {
            Broker broker = new Broker(idempotent);
            boolean acked = new Producer("p1", broker, retries).send("pay $10", faults[i]);
            cells[i] = broker.log().size() + " stored" + (acked ? "" : ", error");
        }
        System.out.printf("%-32s %-18s %-18s%n", label, cells[0], cells[1]);
    }

    static void consumerSide() {
        header("2. Consumer side: 3 payments, the consumer crashes while handling the 2nd");
        for (Strategy s : Strategy.values()) {
            Broker broker = new Broker(true);
            Producer p = new Producer("p1", broker, 3);
            p.send("charge-A", Fault.NONE);
            p.send("charge-B", Fault.NONE);
            p.send("charge-C", Fault.NONE);
            var charges = new Consumer(broker, s).run(1);
            String verdict = switch (s) {
                case COMMIT_THEN_PROCESS -> "B lost (at-most-once)";
                case PROCESS_THEN_COMMIT -> "B charged twice (at-least-once)";
                case IDEMPOTENT -> "each charged once (effectively-once)";
            };
            System.out.printf("%-20s -> %-42s %s%n", s, charges, verdict);
        }
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}

package com.sysdesign.consistency;

import com.sysdesign.consistency.crdt.GCounter;
import com.sysdesign.consistency.crdt.OrSet;
import com.sysdesign.consistency.optimistic.VersionedRepository;
import com.sysdesign.consistency.session.ReplicatedLog;
import com.sysdesign.consistency.session.SessionClient;
import com.sysdesign.consistency.vectorclock.VersionVector;

import java.util.Iterator;

/** Runs every consistency scenario in order. */
public class ConsistencyDemo {

    public static void main(String[] args) {
        sessionGuarantees();
        versionVectors();
        crdts();
        optimisticLocking();
    }

    static void sessionGuarantees() {
        header("1. Eventual consistency vs session guarantees (leader + 2 lagging replicas)");
        var db = new ReplicatedLog(2);
        db.write("profile:alice:name", "Alice");
        db.replicateTo(0, 1);
        db.replicateTo(1, 1);

        // the load balancer alternates replicas 0, 1, 0, 1...
        var plain = new SessionClient(db, roundRobin(), false);
        plain.write("profile:alice:name", "Alice Smith");
        db.replicateTo(0, 2); // replica 0 caught up, replica 1 still lags
        System.out.println("Eventual   : read 1 = " + plain.read("profile:alice:name")
                + "\n             read 2 = " + plain.read("profile:alice:name") + "  <- went back in time");

        var session = new SessionClient(db, roundRobin(), true);
        session.write("profile:alice:name", "A. Smith");
        System.out.println("Session    : read 1 = " + session.read("profile:alice:name")
                + "\n             read 2 = " + session.read("profile:alice:name") + "  <- own write, never older");
    }

    static void versionVectors() {
        header("2. Version vectors detect concurrent writes");
        VersionVector base = VersionVector.empty().increment("n1");
        VersionVector left = base.increment("n1");
        VersionVector right = base.increment("n2");
        System.out.println("base vs left  : " + base.compareTo(left) + "  (left saw base: safe to overwrite)");
        System.out.println("left vs right : " + left.compareTo(right) + " (neither saw the other: keep both, merge)");
        System.out.println("merged        : " + left.merge(right).counters());
    }

    static void crdts() {
        header("3. CRDTs converge without losing updates");
        var cartA = new OrSet<String>();
        cartA.add("book");
        var cartB = cartA.copy();          // replicated before the partition
        cartA.add("pen");                  // side A
        cartB.add("lamp");                 // side B
        cartB.remove("book");              // side B
        cartA.merge(cartB);
        cartB.merge(cartA);
        System.out.println("OR-Set cart after merge: A=" + cartA.elements() + " B=" + cartB.elements()
                + "  (pen kept, unlike last-write-wins)");

        var likesMumbai = new GCounter("mumbai");
        var likesFrankfurt = new GCounter("frankfurt");
        likesMumbai.increment(120);
        likesFrankfurt.increment(80);
        likesMumbai.merge(likesFrankfurt);
        likesMumbai.merge(likesFrankfurt); // merging twice is harmless (idempotent)
        System.out.println("G-Counter likes after merge: " + likesMumbai.value());
    }

    static void optimisticLocking() {
        header("4. Lost update vs optimistic locking (@Version)");
        var repo = new VersionedRepository<Integer>();
        repo.insert("acct-1", 100);
        // two requests read the same balance, each adds money
        var t1 = repo.find("acct-1").orElseThrow();
        var t2 = repo.find("acct-1").orElseThrow();
        repo.blindUpdate("acct-1", t1.value() + 50);
        repo.blindUpdate("acct-1", t2.value() + 30);
        System.out.println("Without version check: balance = " + repo.find("acct-1").orElseThrow().value() + " (expected 180, +50 lost)");

        repo.insert("acct-2", 100);
        var r1 = repo.find("acct-2").orElseThrow();
        var r2 = repo.find("acct-2").orElseThrow();
        repo.update("acct-2", r1.value() + 50, r1.version());
        try {
            repo.update("acct-2", r2.value() + 30, r2.version());
        } catch (VersionedRepository.StaleVersionException e) {
            System.out.println("With @Version: second update rejected -> " + e.getMessage());
            var fresh = repo.find("acct-2").orElseThrow();
            repo.update("acct-2", fresh.value() + 30, fresh.version());
        }
        System.out.println("After reload + retry: balance = " + repo.find("acct-2").orElseThrow().value());
    }

    private static java.util.function.IntSupplier roundRobin() {
        Iterator<Integer> it = java.util.stream.Stream.iterate(0, i -> (i + 1) % 2).iterator();
        return it::next;
    }

    private static void header(String title) {
        System.out.println("\n=== " + title + " ===");
    }
}

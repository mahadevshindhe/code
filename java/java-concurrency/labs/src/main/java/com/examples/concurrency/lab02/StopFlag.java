package com.examples.concurrency.lab02;

/**
 * Lab 02: visibility. Without {@code volatile} the JIT may hoist the read of {@code running}
 * out of the loop and the worker never sees the stop request.
 */
public final class StopFlag {

    private volatile boolean running = true;   // try removing volatile and run main()
    private long iterations;                   // written only by the worker; read after join()

    public void runLoop() {
        long n = 0;
        while (running) {
            n++;
        }
        iterations = n;
    }

    public void stop() {
        running = false;
    }

    public long iterations() {
        return iterations;
    }

    public static void main(String[] args) throws InterruptedException {
        StopFlag flag = new StopFlag();
        Thread worker = Thread.ofPlatform().start(flag::runLoop);
        Thread.sleep(500);
        flag.stop();
        worker.join(2_000);
        System.out.println(worker.isAlive() ? "HUNG: stop was never seen" : "stopped after " + flag.iterations());
    }
}

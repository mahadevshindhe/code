package com.jdktools.memory;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * PROBLEM: off-heap leak. Each "message" gets a fresh 1 MB direct buffer that is kept in
 * a list. The heap stays tiny, heap dumps look clean, yet the process RSS grows until the
 * container is OOMKilled, or the JVM throws
 * {@code OutOfMemoryError: Cannot reserve ... bytes of direct buffer memory}.
 *
 * DIAGNOSE: native memory tracking (NMT).
 * <pre>
 *   java -XX:NativeMemoryTracking=summary ...
 *   jcmd &lt;pid&gt; VM.native_memory baseline
 *   jcmd &lt;pid&gt; VM.native_memory summary.diff   # "Other" grows: NIO direct buffers live there
 * </pre>
 * {@code jcmd <pid> GC.heap_info} stays small: memory is outside the heap.
 * The {@code BufferPoolMXBean "direct"} (printed below, also visible in JConsole) shows it too.
 *
 * FIX: allocate one direct buffer per worker and reuse it ({@code clear()}), or use a pool.
 * Always cap it: {@code -XX:MaxDirectMemorySize}.
 *
 * Run: java -XX:NativeMemoryTracking=summary -XX:MaxDirectMemorySize=512m -cp target/classes com.jdktools.memory.DirectMemoryLeakDemo [fixed]
 */
public class DirectMemoryLeakDemo {

    static final int MB = 1024 * 1024;

    public static void main(String[] args) throws InterruptedException {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)"));
        BufferPoolMXBean direct = ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class).stream()
                .filter(p -> p.getName().equals("direct")).findFirst().orElseThrow();

        List<ByteBuffer> inFlight = new ArrayList<>();
        ByteBuffer reused = ByteBuffer.allocateDirect(MB);
        for (int msg = 1; ; msg++) {
            ByteBuffer buf;
            if (fixed) {
                buf = reused.clear();
            } else {
                buf = ByteBuffer.allocateDirect(MB);
                inFlight.add(buf); // never released
            }
            buf.put((byte) msg);
            if (msg % 10 == 0) {
                System.out.printf("messages=%d direct buffers=%d used=%d MB%n",
                        msg, direct.getCount(), direct.getMemoryUsed() / MB);
            }
            Thread.sleep(50);
        }
    }
}

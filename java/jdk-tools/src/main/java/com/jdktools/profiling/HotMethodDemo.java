package com.jdktools.profiling;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * PROBLEM: a batch job that de-duplicates and validates customer emails is slow and burns
 * CPU and allocations. Nothing looks wrong when reading the code quickly. Two hidden costs:
 * <ul>
 *   <li>{@code String.matches(regex)} compiles a new {@code Pattern} on every call.</li>
 *   <li>{@code List.contains} makes de-duplication O(n^2).</li>
 * </ul>
 *
 * DIAGNOSE with Java Flight Recorder (low overhead, safe in production):
 * <pre>
 *   java -XX:StartFlightRecording=duration=60s,filename=rec.jfr,settings=profile ... HotMethodDemo
 *   # or attach to a running JVM:  jcmd &lt;pid&gt; JFR.start duration=30s filename=rec.jfr settings=profile
 *   jfr view hot-methods rec.jfr          # ArrayList.indexOfRange / Pattern.compile at the top
 *   jfr view allocation-by-site rec.jfr   # Pattern.compile / Pattern$... allocations
 * </pre>
 * Open the same file in JDK Mission Control for flame graphs.
 *
 * FIX: compile the pattern once ({@code static final Pattern}); de-duplicate with a
 * {@link HashSet} (O(1) lookup). Same output, a fraction of the CPU.
 *
 * Run: java -cp target/classes com.jdktools.profiling.HotMethodDemo [fixed]
 */
public class HotMethodDemo {

    static final String EMAIL_REGEX = "[\\w.+-]+@[\\w-]+\\.[a-z]{2,}";
    static final Pattern EMAIL = Pattern.compile(EMAIL_REGEX);

    static List<String> cleanSlow(List<String> raw) {
        List<String> result = new ArrayList<>();
        for (String email : raw) {
            if (email.matches(EMAIL_REGEX) && !result.contains(email)) {
                result.add(email);
            }
        }
        return result;
    }

    static List<String> cleanFast(List<String> raw) {
        Set<String> seen = new HashSet<>();
        List<String> result = new ArrayList<>();
        for (String email : raw) {
            if (EMAIL.matcher(email).matches() && seen.add(email)) {
                result.add(email);
            }
        }
        return result;
    }

    static List<String> sampleEmails(int n) {
        List<String> emails = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            emails.add(i % 10 == 0 ? "not-an-email-" + i : "user" + (i % (n / 2)) + "@example.com");
        }
        return emails;
    }

    public static void main(String[] args) {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)"));
        List<String> raw = sampleEmails(40_000);
        for (int round = 1; round <= 10; round++) {
            long start = System.nanoTime();
            int kept = (fixed ? cleanFast(raw) : cleanSlow(raw)).size();
            System.out.printf("round %d: kept %,d of %,d in %d ms%n", round, kept, raw.size(), (System.nanoTime() - start) / 1_000_000);
        }
    }
}

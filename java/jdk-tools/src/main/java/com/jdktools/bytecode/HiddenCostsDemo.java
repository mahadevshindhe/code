package com.jdktools.bytecode;

/**
 * PROBLEM: code that looks primitive-cheap but is not. The source hides the cost; the
 * bytecode shows it. Use {@code javap} to see what the compiler really generated.
 *
 * <pre>
 *   javap -c -p -cp target/classes com.jdktools.bytecode.HiddenCostsDemo
 * </pre>
 * <ul>
 *   <li>{@link #sumBoxed}: {@code Long.valueOf} + {@code longValue} on every iteration
 *       (autoboxing allocates up to n Long objects).</li>
 *   <li>{@link #sumPrimitive}: only {@code ladd}, no calls.</li>
 *   <li>{@link #greet}: string concatenation compiles to one {@code invokedynamic
 *       makeConcatWithConstants} (JEP 280), not a StringBuilder chain.</li>
 *   <li>{@link #describe}: a pattern-matching switch compiles to {@code invokedynamic
 *       typeSwitch}.</li>
 * </ul>
 * {@code javap -v} also prints the class file version ("major version: 65" = Java 21),
 * which answers "which JDK does this jar need?".
 */
public class HiddenCostsDemo {

    static Long sumBoxed(int n) {
        Long sum = 0L;
        for (int i = 0; i < n; i++) {
            sum += i; // unbox, add, box
        }
        return sum;
    }

    static long sumPrimitive(int n) {
        long sum = 0L;
        for (int i = 0; i < n; i++) {
            sum += i;
        }
        return sum;
    }

    static String greet(String name, int visits) {
        return "Hello " + name + ", visit #" + visits;
    }

    static String describe(Object o) {
        return switch (o) {
            case Integer i when i > 0 -> "positive int";
            case Integer i -> "int";
            case String s -> "string of " + s.length();
            default -> "other";
        };
    }

    public static void main(String[] args) {
        System.out.println(sumBoxed(1_000) + " " + sumPrimitive(1_000) + " " + greet("Ana", 3) + " " + describe(42));
    }
}

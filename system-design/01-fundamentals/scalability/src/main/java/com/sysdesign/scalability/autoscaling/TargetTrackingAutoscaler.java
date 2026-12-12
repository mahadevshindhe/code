package com.sysdesign.scalability.autoscaling;

import java.time.Duration;
import java.time.Instant;

/**
 * Target-tracking autoscaling, the algorithm behind the Kubernetes HPA and AWS target tracking:
 * <pre>desired = ceil(current * currentUtilization / targetUtilization)</pre>
 * The result is clamped to [min, max]. A cooldown after scaling down stops flapping
 * (scaling in and out on every small spike). Scale-up has no cooldown, because being
 * under capacity hurts users while being over capacity only costs money.
 */
public class TargetTrackingAutoscaler {

    private final int min;
    private final int max;
    private final double targetUtilization;
    private final Duration scaleDownCooldown;
    private final double tolerance;

    private int current;
    private Instant lastScaleDown = Instant.MIN;

    /**
     * @param tolerance ignore changes when the utilization ratio is within this band (HPA default 0.1)
     */
    public TargetTrackingAutoscaler(int min, int max, double targetUtilization,
                                    Duration scaleDownCooldown, double tolerance, int initial) {
        if (min < 1 || max < min) throw new IllegalArgumentException("need 1 <= min <= max");
        if (targetUtilization <= 0 || targetUtilization > 1) throw new IllegalArgumentException("target in (0, 1]");
        this.min = min;
        this.max = max;
        this.targetUtilization = targetUtilization;
        this.scaleDownCooldown = scaleDownCooldown;
        this.tolerance = tolerance;
        this.current = Math.clamp(initial, min, max);
    }

    /**
     * Called on each metrics tick.
     *
     * @param avgUtilization average CPU (or other metric) across instances, 0..1+
     * @return the instance count after this tick
     */
    public int evaluate(double avgUtilization, Instant now) {
        double ratio = avgUtilization / targetUtilization;
        if (Math.abs(ratio - 1.0) <= tolerance) return current;

        int desired = Math.clamp((long) Math.ceil(current * ratio), min, max);
        if (desired > current) {
            current = desired;
        } else if (desired < current && !now.isBefore(lastScaleDown.plus(scaleDownCooldown))) {
            current = desired;
            lastScaleDown = now;
        }
        return current;
    }

    public int current() { return current; }
}

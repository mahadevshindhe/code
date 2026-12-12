package com.examples.codesmells.ooabusers.switchstatements.before;

/**
 * Smell: Switch Statements — the bird's behavior depends on a type field. Every new bird type
 * means finding and updating every switch on {@code type}, and each switch reads fields that only
 * matter for one case.
 */
public class Bird {
    public enum Type { EUROPEAN, AFRICAN, NORWEGIAN_BLUE }

    private static final double BASE_SPEED = 10.0;
    private static final double LOAD_FACTOR = 2.0;

    private final Type type;
    private final int numberOfCoconuts;   // only used by AFRICAN
    private final double voltage;         // only used by NORWEGIAN_BLUE
    private final boolean isNailed;       // only used by NORWEGIAN_BLUE

    public Bird(Type type, int numberOfCoconuts, double voltage, boolean isNailed) {
        this.type = type;
        this.numberOfCoconuts = numberOfCoconuts;
        this.voltage = voltage;
        this.isNailed = isNailed;
    }

    public double getSpeed() {
        switch (type) {
            case EUROPEAN:
                return BASE_SPEED;
            case AFRICAN:
                return BASE_SPEED - LOAD_FACTOR * numberOfCoconuts;
            case NORWEGIAN_BLUE:
                return isNailed ? 0 : BASE_SPEED * voltage;
            default:
                throw new IllegalStateException("Unknown bird " + type);
        }
    }

    public String getPlumage() {
        switch (type) {
            case EUROPEAN:
                return "average";
            case AFRICAN:
                return numberOfCoconuts > 2 ? "tired" : "average";
            case NORWEGIAN_BLUE:
                return voltage > 100 ? "scorched" : "beautiful";
            default:
                throw new IllegalStateException("Unknown bird " + type);
        }
    }
}

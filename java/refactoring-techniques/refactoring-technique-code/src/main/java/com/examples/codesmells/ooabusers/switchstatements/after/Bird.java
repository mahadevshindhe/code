package com.examples.codesmells.ooabusers.switchstatements.after;

/**
 * Fix: Replace Type Code with Subclasses, then Replace Conditional with Polymorphism.
 * Each case becomes a type that holds only its own data. Adding a bird means adding one type,
 * and because the interface is sealed, the compiler points out anything that still needs updating.
 */
public sealed interface Bird permits Bird.European, Bird.African, Bird.NorwegianBlue {
    double BASE_SPEED = 10.0;
    double LOAD_FACTOR = 2.0;

    double speed();

    String plumage();

    record European() implements Bird {
        public double speed() { return BASE_SPEED; }
        public String plumage() { return "average"; }
    }

    record African(int numberOfCoconuts) implements Bird {
        public double speed() { return BASE_SPEED - LOAD_FACTOR * numberOfCoconuts; }
        public String plumage() { return numberOfCoconuts > 2 ? "tired" : "average"; }
    }

    record NorwegianBlue(double voltage, boolean isNailed) implements Bird {
        public double speed() { return isNailed ? 0 : BASE_SPEED * voltage; }
        public String plumage() { return voltage > 100 ? "scorched" : "beautiful"; }
    }
}

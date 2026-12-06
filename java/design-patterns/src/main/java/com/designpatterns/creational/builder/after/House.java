package com.designpatterns.creational.builder.after;

/**
 * AFTER: the object is assembled step by step through a fluent builder.
 * Each call names the part it sets, defaults are explicit, and
 * {@link Builder#build()} validates once before the immutable object exists.
 */
public final class House {

    private final int walls;
    private final int doors;
    private final int windows;
    private final boolean hasGarage;
    private final boolean hasPool;
    private final boolean hasGarden;

    private House(Builder builder) {
        this.walls = builder.walls;
        this.doors = builder.doors;
        this.windows = builder.windows;
        this.hasGarage = builder.garage;
        this.hasPool = builder.pool;
        this.hasGarden = builder.garden;
    }

    public static Builder builder() {
        return new Builder();
    }

    public int walls() { return walls; }
    public int doors() { return doors; }
    public int windows() { return windows; }
    public boolean hasGarage() { return hasGarage; }
    public boolean hasPool() { return hasPool; }
    public boolean hasGarden() { return hasGarden; }

    public static final class Builder {
        private int walls = 4;
        private int doors = 1;
        private int windows;
        private boolean garage;
        private boolean pool;
        private boolean garden;

        private Builder() { }

        public Builder walls(int walls) { this.walls = walls; return this; }
        public Builder doors(int doors) { this.doors = doors; return this; }
        public Builder windows(int windows) { this.windows = windows; return this; }
        public Builder withGarage() { this.garage = true; return this; }
        public Builder withPool() { this.pool = true; return this; }
        public Builder withGarden() { this.garden = true; return this; }

        public House build() {
            if (walls < 3) throw new IllegalStateException("A house needs at least 3 walls");
            if (doors < 1) throw new IllegalStateException("A house needs at least 1 door");
            return new House(this);
        }
    }
}

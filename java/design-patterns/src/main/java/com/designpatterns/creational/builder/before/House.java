package com.designpatterns.creational.builder.before;

/**
 * BEFORE: telescoping constructors.
 * <ul>
 *   <li>{@code new House(4, 2, 6, true, false, true)} is unreadable: which boolean is the pool?</li>
 *   <li>Every new optional part needs yet another constructor overload.</li>
 *   <li>No single place validates the combination of arguments.</li>
 * </ul>
 */
public class House {

    private final int walls;
    private final int doors;
    private final int windows;
    private final boolean hasGarage;
    private final boolean hasPool;
    private final boolean hasGarden;

    public House(int walls, int doors, int windows) {
        this(walls, doors, windows, false, false, false);
    }

    public House(int walls, int doors, int windows, boolean hasGarage) {
        this(walls, doors, windows, hasGarage, false, false);
    }

    public House(int walls, int doors, int windows, boolean hasGarage, boolean hasPool, boolean hasGarden) {
        this.walls = walls;
        this.doors = doors;
        this.windows = windows;
        this.hasGarage = hasGarage;
        this.hasPool = hasPool;
        this.hasGarden = hasGarden;
    }

    public int walls() { return walls; }
    public int doors() { return doors; }
    public int windows() { return windows; }
    public boolean hasGarage() { return hasGarage; }
    public boolean hasPool() { return hasPool; }
    public boolean hasGarden() { return hasGarden; }
}

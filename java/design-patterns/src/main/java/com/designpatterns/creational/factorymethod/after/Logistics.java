package com.designpatterns.creational.factorymethod.after;

/**
 * AFTER: creation is delegated to a factory method that subclasses override.
 * The delivery logic only knows the {@link Transport} interface, so a new
 * transport is a new subclass, not an edit to existing code.
 */
public abstract class Logistics {

    /** The factory method. */
    protected abstract Transport createTransport();

    public String planDelivery(String cargo) {
        Transport transport = createTransport();
        return transport.deliver(cargo);
    }
}

class RoadLogistics extends Logistics {
    @Override
    protected Transport createTransport() {
        return new Truck();
    }
}

class SeaLogistics extends Logistics {
    @Override
    protected Transport createTransport() {
        return new Ship();
    }
}

class AirLogistics extends Logistics {
    @Override
    protected Transport createTransport() {
        return new Plane();
    }
}

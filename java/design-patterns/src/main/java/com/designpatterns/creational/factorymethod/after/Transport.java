package com.designpatterns.creational.factorymethod.after;

/** The product interface: every transport the factory method can create. */
public interface Transport {
    String deliver(String cargo);
}

class Truck implements Transport {
    @Override
    public String deliver(String cargo) {
        return "Truck delivers " + cargo + " by road";
    }
}

class Ship implements Transport {
    @Override
    public String deliver(String cargo) {
        return "Ship delivers " + cargo + " by sea";
    }
}

/** Added later without touching any existing class. */
class Plane implements Transport {
    @Override
    public String deliver(String cargo) {
        return "Plane delivers " + cargo + " by air";
    }
}

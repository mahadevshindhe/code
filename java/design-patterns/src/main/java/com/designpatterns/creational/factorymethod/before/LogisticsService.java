package com.designpatterns.creational.factorymethod.before;

/**
 * BEFORE: the service itself decides which concrete transport to create.
 * <ul>
 *   <li>Adding air freight means editing this method (violates Open/Closed).</li>
 *   <li>Delivery logic is coupled to every concrete transport class.</li>
 * </ul>
 */
public class LogisticsService {

    public String planDelivery(String transportType, String cargo) {
        if ("road".equals(transportType)) {
            Truck truck = new Truck();
            return truck.deliver(cargo);
        } else if ("sea".equals(transportType)) {
            Ship ship = new Ship();
            return ship.deliver(cargo);
        }
        throw new IllegalArgumentException("Unknown transport: " + transportType);
    }
}

class Truck {
    String deliver(String cargo) {
        return "Truck delivers " + cargo + " by road";
    }
}

class Ship {
    String deliver(String cargo) {
        return "Ship delivers " + cargo + " by sea";
    }
}

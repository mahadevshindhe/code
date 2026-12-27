package com.architect.orm.lab03;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;

/** One table per class: NOT NULL works on subclass columns, but every polymorphic read joins. */
@Entity
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Entity
    public static class Courier extends Shipment {
        @Column(nullable = false)
        private String trackingNumber;

        protected Courier() {
        }

        public Courier(String trackingNumber) {
            this.trackingNumber = trackingNumber;
        }
    }

    @Entity
    public static class StorePickup extends Shipment {
        @Column(nullable = false)
        private String storeCode;

        protected StorePickup() {
        }

        public StorePickup(String storeCode) {
            this.storeCode = storeCode;
        }
    }
}

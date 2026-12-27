package com.architect.orm.lab03;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;

/** One table for the hierarchy: no joins, but subclass columns must be nullable. */
@Entity
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
public abstract class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Entity
    public static class Card extends Payment {
        private String lastFourDigits;

        protected Card() {
        }

        public Card(String lastFourDigits) {
            this.lastFourDigits = lastFourDigits;
        }
    }

    @Entity
    public static class BankTransfer extends Payment {
        private String iban;

        protected BankTransfer() {
        }

        public BankTransfer(String iban) {
            this.iban = iban;
        }
    }
}

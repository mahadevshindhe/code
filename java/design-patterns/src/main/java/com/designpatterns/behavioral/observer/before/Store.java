package com.designpatterns.behavioral.observer.before;

import java.util.ArrayList;
import java.util.List;

/**
 * BEFORE: the store calls every interested party directly.
 * <ul>
 *   <li>Adding SMS alerts or analytics means editing {@code Store}.</li>
 *   <li>Listeners cannot be added or removed at runtime.</li>
 * </ul>
 */
public class Store {

    private final EmailService email = new EmailService();
    private final AuditLog audit = new AuditLog();

    public void addProduct(String product) {
        email.notifyCustomers("New product: " + product);
        audit.record("New product: " + product);
    }

    EmailService email() { return email; }
    AuditLog audit() { return audit; }
}

class EmailService {
    final List<String> sent = new ArrayList<>();
    void notifyCustomers(String message) { sent.add(message); }
}

class AuditLog {
    final List<String> entries = new ArrayList<>();
    void record(String entry) { entries.add(entry); }
}

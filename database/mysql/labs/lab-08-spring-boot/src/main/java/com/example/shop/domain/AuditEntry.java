package com.example.shop.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "audit_entry")
public class AuditEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String message;

    protected AuditEntry() {}

    public AuditEntry(String message) { this.message = message; }

    public Long getId() { return id; }
    public String getMessage() { return message; }
}

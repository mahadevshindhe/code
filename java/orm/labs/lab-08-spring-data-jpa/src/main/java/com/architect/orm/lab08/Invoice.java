package com.architect.orm.lab08;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.TenantId;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@EntityListeners(AuditingEntityListener.class)
public class Invoice {

    public enum Status { OPEN, PAID }

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    /** Hibernate fills this on insert and adds it to the WHERE clause of every entity query. */
    @TenantId
    private String tenantId;

    private String number;

    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    private Status status = Status.OPEN;

    @Version
    private Long version;

    @CreatedDate
    private Instant createdAt;

    protected Invoice() {
    }

    public Invoice(String number, BigDecimal amount) {
        this.number = number;
        this.amount = amount;
    }

    public void pay() {
        if (status == Status.PAID) {
            throw new IllegalStateException("Invoice " + number + " is already paid");
        }
        status = Status.PAID;
    }

    public Long getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

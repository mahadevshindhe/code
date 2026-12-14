package com.example.shop.repo;

import com.example.shop.domain.AuditEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditRepository extends JpaRepository<AuditEntry, Long> {
    long countByMessage(String message);
}

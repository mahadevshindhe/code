package com.example.shop.repo;

import com.example.shop.domain.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    // topic 45/104: several relay instances can poll concurrently without publishing the same row twice
    @Query(value = """
            SELECT * FROM outbox_event WHERE published_at IS NULL
            ORDER BY id LIMIT :max FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<OutboxEvent> lockUnpublished(@Param("max") int max);

    List<OutboxEvent> findByAggregateTypeAndAggregateId(String aggregateType, String aggregateId);
}

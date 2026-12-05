package com.example.webhook.receiver;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface InboundEventRepository extends JpaRepository<InboundEvent, String> {

    /**
     * Returns 1 if stored, 0 if the id was already seen. ON CONFLICT avoids both the race of
     * check-then-insert and the aborted transaction a caught unique-violation leaves behind.
     */
    @Transactional
    @Modifying
    @Query(value = """
            insert into inbound_event (event_id, event_type, payload, status, received_at)
            values (:eventId, :eventType, :payload, 'RECEIVED', :now)
            on conflict (event_id) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(String eventId, String eventType, String payload, Instant now);

    /** SKIP LOCKED lets several app instances drain the inbox without blocking each other. */
    @Query(value = """
            select * from inbound_event where status = 'RECEIVED'
            order by received_at limit 1 for update skip locked
            """, nativeQuery = true)
    Optional<InboundEvent> lockNextReceived();
}

package com.example.webhook.dispatcher;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OutboundEventRepository extends JpaRepository<OutboundEvent, UUID> {

    @Query(value = """
            select * from outbound_event
            where status = 'PENDING' and next_attempt_at <= :now
            order by next_attempt_at limit :limit
            for update skip locked
            """, nativeQuery = true)
    List<OutboundEvent> lockDue(Instant now, int limit);
}

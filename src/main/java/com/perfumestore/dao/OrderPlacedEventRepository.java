package com.perfumestore.dao;

import com.perfumestore.entity.OrderPlacedEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface OrderPlacedEventRepository extends JpaRepository<OrderPlacedEvent, Long> {

    @Query("""
            select event from OrderPlacedEvent event
            where event.deliveredAt is null
              and (event.nextAttemptAt is null or event.nextAttemptAt <= :now)
            order by event.id
            """)
    List<OrderPlacedEvent> findReady(@Param("now") Instant now, Pageable limit);

    @Transactional
    @Modifying
    @Query("""
            update OrderPlacedEvent event
            set event.deliveredAt = :now, event.nextAttemptAt = null
            where event.id = :id and event.deliveredAt is null
            """)
    void markDelivered(@Param("id") Long id, @Param("now") Instant now);

    @Transactional
    @Modifying
    @Query("""
            update OrderPlacedEvent event set event.nextAttemptAt = :nextAttempt
            where event.id = :id and event.deliveredAt is null
            """)
    void scheduleRetry(@Param("id") Long id, @Param("nextAttempt") Instant nextAttempt);
}

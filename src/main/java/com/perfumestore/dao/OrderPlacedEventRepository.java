package com.perfumestore.dao;

import com.perfumestore.entity.OrderPlacedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderPlacedEventRepository extends JpaRepository<OrderPlacedEvent, Long> {
}

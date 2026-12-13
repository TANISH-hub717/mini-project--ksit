package com.campus.booking.repository;

import com.campus.booking.entity.EventHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EventHistoryRepository extends JpaRepository<EventHistory, Long> {

    List<EventHistory> findByBookingIdOrderByCreatedAtDescIdDesc(Long bookingId);

    List<EventHistory> findTop200ByOrderByCreatedAtDescIdDesc();
}

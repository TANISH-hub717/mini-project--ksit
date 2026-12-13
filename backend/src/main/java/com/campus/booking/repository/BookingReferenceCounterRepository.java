package com.campus.booking.repository;

import com.campus.booking.entity.BookingReferenceCounter;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BookingReferenceCounterRepository extends JpaRepository<BookingReferenceCounter, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM BookingReferenceCounter c WHERE c.id = :id")
    Optional<BookingReferenceCounter> findByIdWithLock(@Param("id") Integer id);
}

package com.campus.booking.repository;

import com.campus.booking.entity.Venue;
import com.campus.booking.entity.VenueType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VenueRepository extends JpaRepository<Venue, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Venue v WHERE v.id = :id")
    Optional<Venue> findByIdWithLock(@Param("id") Long id);
    List<Venue> findAllByIsActiveTrueOrderByNameAsc();
    List<Venue> findAllByIsFeaturedTrueAndIsActiveTrueOrderByFeaturedOrderAscNameAsc();
    List<Venue> findByTypeAndIsActiveTrueOrderByNameAsc(VenueType type);
    List<Venue> findAllByOrderByNameAsc();
    boolean existsByNameIgnoreCase(String name);
    java.util.Optional<Venue> findByNameIgnoreCase(String name);
    long countByIsActiveTrue();
}

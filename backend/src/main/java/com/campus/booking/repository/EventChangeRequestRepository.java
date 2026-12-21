package com.campus.booking.repository;

import com.campus.booking.entity.ChangeRequestStatus;
import com.campus.booking.entity.ChangeRequestType;
import com.campus.booking.entity.EventChangeRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EventChangeRequestRepository extends JpaRepository<EventChangeRequest, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM EventChangeRequest r WHERE r.id = :id")
    Optional<EventChangeRequest> findByIdWithLock(@Param("id") Long id);

    List<EventChangeRequest> findByBookingIdOrderByCreatedAtDesc(Long bookingId);

    List<EventChangeRequest> findByRequestedByIdOrderByCreatedAtDesc(Long userId);

    List<EventChangeRequest> findAllByOrderByCreatedAtDesc();

    List<EventChangeRequest> findByStatusOrderByCreatedAtDesc(ChangeRequestStatus status);

    boolean existsByBookingIdAndStatus(Long bookingId, ChangeRequestStatus status);

    boolean existsByBookingIdAndRequestTypeAndStatus(Long bookingId, ChangeRequestType requestType, ChangeRequestStatus status);

    List<EventChangeRequest> findByBookingIdAndStatus(Long bookingId, ChangeRequestStatus status);

    long countByStatus(ChangeRequestStatus status);

    @Query("SELECT r FROM EventChangeRequest r WHERE r.status = :status " +
           "AND (r.currentVenue.id = :venueId OR r.proposedVenue.id = :venueId)")
    List<EventChangeRequest> findByStatusAndReferencingVenue(@Param("status") ChangeRequestStatus status,
                                                             @Param("venueId") Long venueId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE EventChangeRequest r SET r.currentVenue = NULL, " +
           "r.currentVenueNameSnapshot = COALESCE(NULLIF(r.currentVenueNameSnapshot, ''), :venueName) " +
           "WHERE r.currentVenue.id = :venueId")
    int detachDeletedCurrentVenue(@Param("venueId") Long venueId,
                                  @Param("venueName") String venueName);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE EventChangeRequest r SET r.proposedVenue = NULL, " +
           "r.proposedVenueNameSnapshot = COALESCE(NULLIF(r.proposedVenueNameSnapshot, ''), :venueName), " +
           "r.proposedVenueCapacitySnapshot = COALESCE(r.proposedVenueCapacitySnapshot, :venueCapacity) " +
           "WHERE r.proposedVenue.id = :venueId")
    int detachDeletedProposedVenue(@Param("venueId") Long venueId,
                                   @Param("venueName") String venueName,
                                   @Param("venueCapacity") Integer venueCapacity);
}

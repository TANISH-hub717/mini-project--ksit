package com.campus.booking.service;

import com.campus.booking.dto.EventHistoryResponse;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.EventHistory;
import com.campus.booking.entity.User;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.EventHistoryRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@SuppressWarnings("null")
public class EventHistoryService {

    private final EventHistoryRepository eventHistoryRepository;
    private final BookingRepository bookingRepository;

    public EventHistoryService(EventHistoryRepository eventHistoryRepository, BookingRepository bookingRepository) {
        this.eventHistoryRepository = eventHistoryRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public void record(Booking booking, String actionType, String previousValue, String newValue, User actor, String reason) {
        String actorName = actor != null ? actor.getFullName() : "System";
        String actorRole = actor != null ? actor.getRole() : "SYSTEM";
        EventHistory entry = new EventHistory(
                booking,
                actionType,
                previousValue,
                newValue,
                actor,
                actorName,
                actorRole,
                reason
        );
        eventHistoryRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<EventHistoryResponse> getHistoryForBooking(Long bookingId, User currentUser, boolean isAdmin) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + bookingId));

        if (!isAdmin && !booking.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view this event's history");
        }

        return eventHistoryRepository.findByBookingIdOrderByCreatedAtDescIdDesc(bookingId)
                .stream()
                .map(EventHistoryResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EventHistoryResponse> getAllAuditLogs() {
        return eventHistoryRepository.findTop200ByOrderByCreatedAtDescIdDesc()
                .stream()
                .map(EventHistoryResponse::fromEntity)
                .collect(Collectors.toList());
    }
}

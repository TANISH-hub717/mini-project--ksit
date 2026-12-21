package com.campus.booking.service;

import com.campus.booking.entity.Booking;
import com.campus.booking.entity.BookingStatus;
import com.campus.booking.repository.BookingRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Shared conflict and availability evaluator enforcing the mandatory
 * 30-minute inter-event buffer for every venue reservation path.
 */
@Component
public class BookingConflictChecker {

    public static final int INTER_EVENT_BUFFER_MINUTES = 30;
    private static final int BUFFER_SECONDS = INTER_EVENT_BUFFER_MINUTES * 60;
    private static final int MAX_DAY_SECONDS = 23 * 3600 + 59 * 60 + 59;
    private static final DateTimeFormatter HHMM_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    private final BookingRepository bookingRepository;

    public BookingConflictChecker(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    public record ConflictEvaluation(
            boolean hasConflict,
            boolean directOverlap,
            boolean bufferConflict,
            List<Booking> activeDayBookings,
            Booking firstConflict,
            LocalTime earliestAvailableStartTime,
            String message
    ) {}

    public ConflictEvaluation evaluate(
            Long venueId,
            LocalDate eventDate,
            LocalTime startTime,
            LocalTime endTime,
            boolean isWholeDay,
            Collection<BookingStatus> blockingStatuses,
            Long excludeBookingId) {

        List<Booking> dayBookings = bookingRepository
                .findByVenueIdAndEventDateAndStatusIn(venueId, eventDate, blockingStatuses)
                .stream()
                .filter(Objects::nonNull)
                .filter(b -> excludeBookingId == null || !Objects.equals(b.getId(), excludeBookingId))
                .sorted(Comparator
                        .comparing((Booking b) -> b.getStartTime() != null ? b.getStartTime() : LocalTime.MIN)
                        .thenComparing(b -> b.getEndTime() != null ? b.getEndTime() : LocalTime.MIN))
                .collect(Collectors.toList());

        boolean directOverlap = false;
        boolean bufferConflict = false;
        boolean existingHasWholeDay = false;
        Booking firstConflict = null;

        int pStart = startTime != null ? startTime.toSecondOfDay() : 0;
        int pEnd = endTime != null ? endTime.toSecondOfDay() : MAX_DAY_SECONDS;

        for (Booking existing : dayBookings) {
            boolean existingWhole = isWholeDayBooking(existing);
            if (existingWhole) {
                existingHasWholeDay = true;
            }

            if (isWholeDay || existingWhole) {
                directOverlap = true;
                if (firstConflict == null) {
                    firstConflict = existing;
                }
                continue;
            }

            int eStart = existing.getStartTime().toSecondOfDay();
            int eEnd = existing.getEndTime().toSecondOfDay();

            boolean overlapsDirectly = eStart < pEnd && eEnd > pStart;
            boolean respectsBuffer = (pEnd + BUFFER_SECONDS <= eStart) || (eEnd + BUFFER_SECONDS <= pStart);

            if (overlapsDirectly) {
                directOverlap = true;
                if (firstConflict == null) {
                    firstConflict = existing;
                }
            } else if (!respectsBuffer) {
                bufferConflict = true;
                if (firstConflict == null) {
                    firstConflict = existing;
                }
            }
        }

        boolean hasConflict = directOverlap || bufferConflict;
        if (!hasConflict) {
            String okMsg = isWholeDay
                    ? "Venue is available for Whole Day reservation"
                    : "Venue is available for the selected slot (30-minute inter-event buffer respected)";
            return new ConflictEvaluation(false, false, false, dayBookings, null, startTime, okMsg);
        }

        LocalTime earliest = (isWholeDay || existingHasWholeDay)
                ? null
                : findEarliestAvailableStart(dayBookings, eventDate, pStart, pEnd - pStart);

        String message = buildConflictMessage(
                isWholeDay,
                existingHasWholeDay,
                directOverlap,
                bufferConflict,
                firstConflict,
                earliest
        );

        return new ConflictEvaluation(true, directOverlap, bufferConflict, dayBookings, firstConflict, earliest, message);
    }

    private boolean isWholeDayBooking(Booking booking) {
        if (Boolean.TRUE.equals(booking.getWholeDay())) {
            return true;
        }
        return LocalTime.MIDNIGHT.equals(booking.getStartTime())
                && booking.getEndTime() != null
                && !booking.getEndTime().isBefore(LocalTime.of(23, 59));
    }

    private LocalTime findEarliestAvailableStart(
            List<Booking> dayBookings,
            LocalDate eventDate,
            int requestedStartSec,
            int durationSec) {

        if (durationSec <= 0 || requestedStartSec < 0 || durationSec > MAX_DAY_SECONDS) {
            return null;
        }

        // First look for the earliest conflict-free slot at or after each existing booking's +30m buffer
        // whose start is >= requestedStartSec.
        List<Integer> forwardCandidates = dayBookings.stream()
                .map(b -> b.getEndTime().toSecondOfDay() + BUFFER_SECONDS)
                .filter(c -> c >= requestedStartSec && c + durationSec <= MAX_DAY_SECONDS)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        for (int candStart : forwardCandidates) {
            if (isWindowConflictFree(dayBookings, candStart, candStart + durationSec)) {
                return LocalTime.ofSecondOfDay(candStart);
            }
        }

        // Fallback: search earlier in the same day (not in the past if today)
        int minAllowedStart = LocalDate.now().equals(eventDate)
                ? Math.min(MAX_DAY_SECONDS, LocalTime.now().toSecondOfDay())
                : 0;

        if (isWindowConflictFree(dayBookings, minAllowedStart, minAllowedStart + durationSec)
                && minAllowedStart + durationSec <= MAX_DAY_SECONDS) {
            return LocalTime.ofSecondOfDay(minAllowedStart);
        }

        List<Integer> allCandidates = dayBookings.stream()
                .map(b -> b.getEndTime().toSecondOfDay() + BUFFER_SECONDS)
                .filter(c -> c >= minAllowedStart && c + durationSec <= MAX_DAY_SECONDS)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        for (int candStart : allCandidates) {
            if (isWindowConflictFree(dayBookings, candStart, candStart + durationSec)) {
                return LocalTime.ofSecondOfDay(candStart);
            }
        }

        return null;
    }

    private boolean isWindowConflictFree(List<Booking> dayBookings, int startSec, int endSec) {
        if (startSec < 0 || endSec > MAX_DAY_SECONDS || startSec >= endSec) {
            return false;
        }
        for (Booking existing : dayBookings) {
            if (isWholeDayBooking(existing)) {
                return false;
            }
            int eStart = existing.getStartTime().toSecondOfDay();
            int eEnd = existing.getEndTime().toSecondOfDay();
            boolean respectsBuffer = (endSec + BUFFER_SECONDS <= eStart) || (eEnd + BUFFER_SECONDS <= startSec);
            if (!respectsBuffer) {
                return false;
            }
        }
        return true;
    }

    private String buildConflictMessage(
            boolean requestedWholeDay,
            boolean existingWholeDay,
            boolean directOverlap,
            boolean bufferConflict,
            Booking firstConflict,
            LocalTime earliest) {

        if (existingWholeDay) {
            return "Venue has a Whole Day reservation on this date and is unavailable.";
        }
        if (requestedWholeDay) {
            return "Venue already has an existing booking on this date; Whole Day reservation is unavailable.";
        }

        String existingRange = firstConflict != null
                ? firstConflict.getStartTime().format(HHMM_FMT) + "–" + firstConflict.getEndTime().format(HHMM_FMT)
                : "another event";

        String base;
        if (bufferConflict && !directOverlap) {
            base = "Conflicts with the mandatory 30-minute inter-event buffer around existing booking (" + existingRange + ").";
        } else {
            base = "Venue has an overlapping booking (" + existingRange + ") or conflicts with the mandatory 30-minute inter-event buffer.";
        }

        if (earliest != null) {
            return base + " Earliest available start time: " + earliest.format(HHMM_FMT) + ".";
        }
        return base + " No remaining slot of this duration fits on the selected date.";
    }
}

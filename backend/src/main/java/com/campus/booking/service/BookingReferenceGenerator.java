package com.campus.booking.service;

import com.campus.booking.entity.BookingReferenceCounter;
import com.campus.booking.entity.VenueType;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.BookingReferenceCounterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Service
public class BookingReferenceGenerator {

    private static final DateTimeFormatter REF_DATE_FMT = DateTimeFormatter.ofPattern("ddMMyy");

    private final BookingReferenceCounterRepository referenceCounterRepository;

    public BookingReferenceGenerator(BookingReferenceCounterRepository referenceCounterRepository) {
        this.referenceCounterRepository = referenceCounterRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public synchronized String nextReference(LocalDate eventDate, VenueType venueType) {
        BookingReferenceCounter counter = referenceCounterRepository.findByIdWithLock(1)
                .orElseGet(() -> referenceCounterRepository.saveAndFlush(new BookingReferenceCounter(1, 1)));

        int seq = counter.getNextSeq() != null ? counter.getNextSeq() : 1;
        if (seq > 9999) {
            throw new BadRequestException("Maximum booking reference sequence (9999) reached. Please contact an administrator.");
        }

        counter.setNextSeq(seq + 1);
        referenceCounterRepository.saveAndFlush(counter);

        String datePart = eventDate.format(REF_DATE_FMT);
        String venueCode = switch (venueType) {
            case AUDITORIUM -> "AUD";
            case SEMINAR_HALL -> "SEM";
            case CONFERENCE_HALL -> "CON";
            case LABORATORY -> "LAB";
        };
        return String.format("KSIT-%s-%s-%04d", datePart, venueCode, seq);
    }
}

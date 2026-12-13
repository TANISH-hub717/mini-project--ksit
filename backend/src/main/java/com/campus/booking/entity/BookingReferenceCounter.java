package com.campus.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "booking_reference_counter")
public class BookingReferenceCounter {

    @Id
    private Integer id;

    @Column(name = "next_seq", nullable = false)
    private Integer nextSeq;

    public BookingReferenceCounter() {
    }

    public BookingReferenceCounter(Integer id, Integer nextSeq) {
        this.id = id;
        this.nextSeq = nextSeq;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getNextSeq() {
        return nextSeq;
    }

    public void setNextSeq(Integer nextSeq) {
        this.nextSeq = nextSeq;
    }
}

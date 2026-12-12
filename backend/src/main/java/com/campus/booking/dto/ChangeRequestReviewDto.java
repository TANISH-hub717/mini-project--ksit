package com.campus.booking.dto;

import com.campus.booking.entity.ChangeRequestStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ChangeRequestReviewDto {

    @NotNull(message = "Review status is required (APPROVED or REJECTED)")
    private ChangeRequestStatus status;

    @Size(max = 2000, message = "Review remarks must not exceed 2000 characters")
    private String reviewRemarks;

    public ChangeRequestStatus getStatus() { return status; }
    public void setStatus(ChangeRequestStatus status) { this.status = status; }

    public String getReviewRemarks() { return reviewRemarks; }
    public void setReviewRemarks(String reviewRemarks) { this.reviewRemarks = reviewRemarks; }
}

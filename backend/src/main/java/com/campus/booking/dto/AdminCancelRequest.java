package com.campus.booking.dto;

import jakarta.validation.constraints.Size;

public class AdminCancelRequest {

    @Size(max = 2000, message = "Cancellation reason must not exceed 2000 characters")
    private String reason;

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}

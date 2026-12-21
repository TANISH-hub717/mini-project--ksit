package com.campus.booking.dto;

public record AdminTransferTargetCheckResponse(
        boolean exists,
        boolean eligible,
        String fullName,
        String role,
        String approvalStatus,
        String message
) {
}

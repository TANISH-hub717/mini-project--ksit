package com.campus.booking.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public class ReorderIdsRequest {

    @NotEmpty(message = "Ordered IDs list cannot be empty")
    private List<Long> orderedIds;

    public ReorderIdsRequest() {
    }

    public ReorderIdsRequest(List<Long> orderedIds) {
        this.orderedIds = orderedIds;
    }

    public List<Long> getOrderedIds() {
        return orderedIds;
    }

    public void setOrderedIds(List<Long> orderedIds) {
        this.orderedIds = orderedIds;
    }
}

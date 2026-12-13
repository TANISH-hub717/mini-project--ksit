package com.campus.booking.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public class VenueMediaUpdateRequest {

    @Size(max = 255, message = "Caption must not exceed 255 characters")
    private String caption;

    @Min(value = 0, message = "Display order must be zero or positive")
    private Integer displayOrder;

    private Boolean isPrimary;

    public String getCaption() { return caption; }
    public void setCaption(String caption) { this.caption = caption; }

    public Integer getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }

    public Boolean getIsPrimary() { return isPrimary; }
    public void setIsPrimary(Boolean isPrimary) { this.isPrimary = isPrimary; }
}

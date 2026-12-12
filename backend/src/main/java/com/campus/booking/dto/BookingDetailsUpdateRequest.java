package com.campus.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class BookingDetailsUpdateRequest {

    @NotBlank(message = "Event title is required")
    @Size(max = 200, message = "Event title must not exceed 200 characters")
    private String title;

    @Size(max = 3000, message = "Purpose must not exceed 3000 characters")
    private String purpose;

    @Size(max = 1500, message = "Equipment requirements must not exceed 1500 characters")
    private String equipmentRequirements;

    @Size(max = 1500, message = "Setup requirements must not exceed 1500 characters")
    private String setupRequirements;

    @Size(max = 1500, message = "Additional remarks must not exceed 1500 characters")
    private String additionalRemarks;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }

    public String getEquipmentRequirements() { return equipmentRequirements; }
    public void setEquipmentRequirements(String equipmentRequirements) { this.equipmentRequirements = equipmentRequirements; }

    public String getSetupRequirements() { return setupRequirements; }
    public void setSetupRequirements(String setupRequirements) { this.setupRequirements = setupRequirements; }

    public String getAdditionalRemarks() { return additionalRemarks; }
    public void setAdditionalRemarks(String additionalRemarks) { this.additionalRemarks = additionalRemarks; }
}

package com.campus.booking.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

public class AdminDirectBookingUpdateRequest {

    @NotBlank(message = "Event title is required")
    @Size(max = 200, message = "Event title must not exceed 200 characters")
    private String title;

    @Size(max = 3000, message = "Purpose must not exceed 3000 characters")
    private String purpose;

    @NotNull(message = "Venue ID is required")
    private Long venueId;

    @NotNull(message = "Event date is required")
    private LocalDate eventDate;

    private LocalTime startTime;

    private LocalTime endTime;

    private Boolean wholeDay;

    @NotNull(message = "Expected attendees count is required")
    @Min(value = 1, message = "Attendees must be at least 1")
    private Integer attendees;

    @Size(max = 1500)
    private String equipmentRequirements;

    @Size(max = 1500)
    private String setupRequirements;

    @Size(max = 1500)
    private String additionalRemarks;

    @NotBlank(message = "Administrative reason for modification is required")
    @Size(max = 2000)
    private String reason;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }

    public Long getVenueId() { return venueId; }
    public void setVenueId(Long venueId) { this.venueId = venueId; }

    public LocalDate getEventDate() { return eventDate; }
    public void setEventDate(LocalDate eventDate) { this.eventDate = eventDate; }

    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }

    public Boolean getWholeDay() { return wholeDay; }
    public void setWholeDay(Boolean wholeDay) { this.wholeDay = wholeDay; }

    public Integer getAttendees() { return attendees; }
    public void setAttendees(Integer attendees) { this.attendees = attendees; }

    public String getEquipmentRequirements() { return equipmentRequirements; }
    public void setEquipmentRequirements(String equipmentRequirements) { this.equipmentRequirements = equipmentRequirements; }

    public String getSetupRequirements() { return setupRequirements; }
    public void setSetupRequirements(String setupRequirements) { this.setupRequirements = setupRequirements; }

    public String getAdditionalRemarks() { return additionalRemarks; }
    public void setAdditionalRemarks(String additionalRemarks) { this.additionalRemarks = additionalRemarks; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}

package com.campus.booking.dto;

import com.campus.booking.entity.ChangeRequestType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

public class EventChangeRequestCreateDto {

    @NotNull(message = "Request type is required")
    private ChangeRequestType requestType;

    private Long proposedVenueId;
    private LocalDate proposedEventDate;
    private LocalTime proposedStartTime;
    private LocalTime proposedEndTime;
    private Boolean proposedWholeDay;

    @Min(value = 1, message = "Proposed attendees must be at least 1")
    private Integer proposedAttendees;

    @NotBlank(message = "Reason is required")
    @Size(max = 2000, message = "Reason must not exceed 2000 characters")
    private String reason;

    @Size(max = 2000, message = "Remarks must not exceed 2000 characters")
    private String remarks;

    public ChangeRequestType getRequestType() { return requestType; }
    public void setRequestType(ChangeRequestType requestType) { this.requestType = requestType; }

    public Long getProposedVenueId() { return proposedVenueId; }
    public void setProposedVenueId(Long proposedVenueId) { this.proposedVenueId = proposedVenueId; }

    public LocalDate getProposedEventDate() { return proposedEventDate; }
    public void setProposedEventDate(LocalDate proposedEventDate) { this.proposedEventDate = proposedEventDate; }

    public LocalTime getProposedStartTime() { return proposedStartTime; }
    public void setProposedStartTime(LocalTime proposedStartTime) { this.proposedStartTime = proposedStartTime; }

    public LocalTime getProposedEndTime() { return proposedEndTime; }
    public void setProposedEndTime(LocalTime proposedEndTime) { this.proposedEndTime = proposedEndTime; }

    public Boolean getProposedWholeDay() { return proposedWholeDay; }
    public void setProposedWholeDay(Boolean proposedWholeDay) { this.proposedWholeDay = proposedWholeDay; }

    public Integer getProposedAttendees() { return proposedAttendees; }
    public void setProposedAttendees(Integer proposedAttendees) { this.proposedAttendees = proposedAttendees; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
}

package com.campus.booking.dto;

import com.campus.booking.entity.VenueMediaType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class VenueMediaUrlRequest {

    @NotBlank(message = "Image URL is required")
    @Size(max = 2000, message = "Image URL must not exceed 2000 characters")
    private String mediaUrl;

    private VenueMediaType mediaType = VenueMediaType.IMAGE;

    @Size(max = 255, message = "Caption must not exceed 255 characters")
    private String caption;

    private Boolean isPrimary;

    public String getMediaUrl() { return mediaUrl; }
    public void setMediaUrl(String mediaUrl) { this.mediaUrl = mediaUrl; }

    public VenueMediaType getMediaType() { return mediaType; }
    public void setMediaType(VenueMediaType mediaType) { this.mediaType = mediaType; }

    public String getCaption() { return caption; }
    public void setCaption(String caption) { this.caption = caption; }

    public Boolean getIsPrimary() { return isPrimary; }
    public void setIsPrimary(Boolean isPrimary) { this.isPrimary = isPrimary; }
}

package com.campus.booking.dto;

import com.campus.booking.entity.VenueMedia;
import com.campus.booking.entity.VenueMediaSourceType;
import com.campus.booking.entity.VenueMediaType;

import java.time.LocalDateTime;

public class VenueMediaResponse {

    private Long id;
    private Long venueId;
    private VenueMediaType mediaType;
    private VenueMediaSourceType sourceType;
    private String mediaUrl;
    private String caption;
    private Integer displayOrder;
    private Boolean isPrimary;
    private String mimeType;
    private Integer width;
    private Integer height;
    private Long fileSize;
    private LocalDateTime createdAt;

    public static VenueMediaResponse fromEntity(VenueMedia m) {
        if (m == null) return null;
        VenueMediaResponse dto = new VenueMediaResponse();
        dto.setId(m.getId());
        dto.setVenueId(m.getVenue() != null ? m.getVenue().getId() : null);
        dto.setMediaType(m.getMediaType());
        dto.setSourceType(m.getSourceType());
        dto.setMediaUrl(m.getMediaUrl());
        dto.setCaption(m.getCaption());
        dto.setDisplayOrder(m.getDisplayOrder());
        dto.setIsPrimary(Boolean.TRUE.equals(m.getIsPrimary()));
        dto.setMimeType(m.getMimeType());
        dto.setWidth(m.getWidth());
        dto.setHeight(m.getHeight());
        dto.setFileSize(m.getFileSize());
        dto.setCreatedAt(m.getCreatedAt());
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getVenueId() { return venueId; }
    public void setVenueId(Long venueId) { this.venueId = venueId; }

    public VenueMediaType getMediaType() { return mediaType; }
    public void setMediaType(VenueMediaType mediaType) { this.mediaType = mediaType; }

    public VenueMediaSourceType getSourceType() { return sourceType; }
    public void setSourceType(VenueMediaSourceType sourceType) { this.sourceType = sourceType; }

    public String getMediaUrl() { return mediaUrl; }
    public void setMediaUrl(String mediaUrl) { this.mediaUrl = mediaUrl; }

    public String getCaption() { return caption; }
    public void setCaption(String caption) { this.caption = caption; }

    public Integer getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }

    public Boolean getIsPrimary() { return isPrimary; }
    public void setIsPrimary(Boolean isPrimary) { this.isPrimary = isPrimary; }

    public String getMimeType() { return mimeType; }
    public void setMimeType(String mimeType) { this.mimeType = mimeType; }

    public Integer getWidth() { return width; }
    public void setWidth(Integer width) { this.width = width; }

    public Integer getHeight() { return height; }
    public void setHeight(Integer height) { this.height = height; }

    public Long getFileSize() { return fileSize; }
    public void setFileSize(Long fileSize) { this.fileSize = fileSize; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}

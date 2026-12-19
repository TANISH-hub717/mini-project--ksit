package com.campus.booking.dto;

import com.campus.booking.entity.VenueMediaType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public class FeaturedVenuesRequest {

    private List<Long> venueIds;

    @Valid
    private List<FeaturedVenueItem> items;

    public FeaturedVenuesRequest() {
    }

    public FeaturedVenuesRequest(List<Long> venueIds) {
        this.venueIds = venueIds;
    }

    public List<Long> getVenueIds() {
        return venueIds;
    }

    public void setVenueIds(List<Long> venueIds) {
        this.venueIds = venueIds;
    }

    public List<FeaturedVenueItem> getItems() {
        return items;
    }

    public void setItems(List<FeaturedVenueItem> items) {
        this.items = items;
    }

    public static class FeaturedVenueItem {

        @NotNull(message = "venueId is required")
        private Long venueId;

        private Long mediaId;

        private VenueMediaType displayMode;

        public FeaturedVenueItem() {
        }

        public FeaturedVenueItem(Long venueId, Long mediaId, VenueMediaType displayMode) {
            this.venueId = venueId;
            this.mediaId = mediaId;
            this.displayMode = displayMode;
        }

        public Long getVenueId() {
            return venueId;
        }

        public void setVenueId(Long venueId) {
            this.venueId = venueId;
        }

        public Long getMediaId() {
            return mediaId;
        }

        public void setMediaId(Long mediaId) {
            this.mediaId = mediaId;
        }

        public VenueMediaType getDisplayMode() {
            return displayMode;
        }

        public void setDisplayMode(VenueMediaType displayMode) {
            this.displayMode = displayMode;
        }
    }
}

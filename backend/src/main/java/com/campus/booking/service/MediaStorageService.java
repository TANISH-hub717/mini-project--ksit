package com.campus.booking.service;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface MediaStorageService {

    /**
     * Validates and stores an uploaded image binary, returning its storage key and access URL.
     */
    StoredMediaResult storeVenueImage(Long venueId, MultipartFile file);

    /**
     * Deletes a previously stored binary by its storage key (no-op if already absent).
     */
    void deleteByStorageKey(String storageKey);

    /**
     * Loads a stored binary as a Spring Resource when served via the backend.
     */
    Resource loadAsResource(String storageKey);
}

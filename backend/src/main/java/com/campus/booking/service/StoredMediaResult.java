package com.campus.booking.service;

public record StoredMediaResult(
        String storageKey,
        String mediaUrl,
        String mimeType,
        Integer width,
        Integer height,
        Long fileSize
) {
}

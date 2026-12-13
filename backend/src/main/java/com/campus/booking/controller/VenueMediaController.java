package com.campus.booking.controller;

import com.campus.booking.dto.ApiResponse;
import com.campus.booking.dto.VenueMediaResponse;
import com.campus.booking.dto.VenueMediaUpdateRequest;
import com.campus.booking.dto.VenueMediaUrlRequest;
import com.campus.booking.entity.VenueMediaType;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.VenueMediaService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/venues/{venueId}/media")
public class VenueMediaController {

    private final VenueMediaService venueMediaService;

    public VenueMediaController(VenueMediaService venueMediaService) {
        this.venueMediaService = venueMediaService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<VenueMediaResponse>>> getVenueMedia(
            @PathVariable Long venueId,
            @AuthenticationPrincipal UserPrincipal principal) {
        boolean isAdmin = isAdmin(principal);
        List<VenueMediaResponse> media = venueMediaService.getVenueMedia(venueId, isAdmin);
        return ResponseEntity.ok(ApiResponse.ok(media));
    }

    @PostMapping("/url")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VenueMediaResponse>> addMediaByUrl(
            @PathVariable Long venueId,
            @Valid @RequestBody VenueMediaUrlRequest request) {
        VenueMediaResponse response = venueMediaService.addMediaByUrl(venueId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Venue media URL added successfully", response));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VenueMediaResponse>> uploadMedia(
            @PathVariable Long venueId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "mediaType", required = false, defaultValue = "IMAGE") VenueMediaType mediaType,
            @RequestParam(value = "caption", required = false) String caption,
            @RequestParam(value = "isPrimary", required = false) Boolean isPrimary) {
        VenueMediaResponse response = venueMediaService.uploadMedia(venueId, file, mediaType, caption, isPrimary);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Venue media uploaded successfully", response));
    }

    @PutMapping("/{mediaId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VenueMediaResponse>> updateMedia(
            @PathVariable Long venueId,
            @PathVariable Long mediaId,
            @Valid @RequestBody VenueMediaUpdateRequest request) {
        VenueMediaResponse response = venueMediaService.updateMedia(venueId, mediaId, request);
        return ResponseEntity.ok(ApiResponse.ok("Venue media updated successfully", response));
    }

    @PutMapping("/{mediaId}/primary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VenueMediaResponse>> setPrimaryMedia(
            @PathVariable Long venueId,
            @PathVariable Long mediaId) {
        VenueMediaResponse response = venueMediaService.setPrimaryMedia(venueId, mediaId);
        return ResponseEntity.ok(ApiResponse.ok("Primary image updated", response));
    }

    @DeleteMapping("/{mediaId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteMedia(
            @PathVariable Long venueId,
            @PathVariable Long mediaId) {
        venueMediaService.deleteMedia(venueId, mediaId);
        return ResponseEntity.ok(ApiResponse.ok("Venue media deleted successfully", null));
    }

    @GetMapping("/files/{fileName:.+}")
    public ResponseEntity<Resource> serveUploadedMedia(
            @PathVariable Long venueId,
            @PathVariable String fileName,
            @AuthenticationPrincipal UserPrincipal principal) {
        Resource resource = venueMediaService.loadVenueFileResource(venueId, fileName, isAdmin(principal));
        MediaType contentType = detectMediaType(fileName);
        return ResponseEntity.ok()
                .contentType(contentType)
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(resource);
    }

    private boolean isAdmin(UserPrincipal principal) {
        return principal != null
                && principal.getUser() != null
                && "ROLE_ADMIN".equals(principal.getUser().getRole());
    }

    private MediaType detectMediaType(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".gif")) return MediaType.IMAGE_GIF;
        if (lower.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }
}

package com.campus.booking.service;

import com.campus.booking.config.MediaStorageProperties;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.ResourceNotFoundException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@ConditionalOnProperty(name = "app.media.storage-provider", havingValue = "local", matchIfMissing = true)
public class LocalMediaStorageService implements MediaStorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalMediaStorageService.class);

    private static final Map<String, String> FORMAT_TO_MIME = Map.of(
            "jpeg", "image/jpeg",
            "jpg", "image/jpeg",
            "png", "image/png",
            "gif", "image/gif"
    );

    private static final Map<String, String> MIME_TO_EXT = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/gif", "gif",
            "image/webp", "webp"
    );

    private final MediaStorageProperties properties;
    private final Environment environment;
    private Path rootLocation;

    public LocalMediaStorageService(MediaStorageProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @PostConstruct
    void init() {
        this.rootLocation = Paths.get(properties.getLocalDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootLocation);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize local media storage directory", ex);
        }

        if (Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
            log.warn("LocalMediaStorageService is active under 'prod' profile. Local filesystem storage is NOT persistent across container redeploys; configure an external MediaStorageService provider for production uploads.");
        }
    }

    @Override
    public StoredMediaResult storeVenueImage(Long venueId, MultipartFile file) {
        if (venueId == null || venueId <= 0) {
            throw new BadRequestException("Invalid venue identifier");
        }
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please select a non-empty image file to upload");
        }
        if (file.getSize() > properties.getMaxFileSizeBytes()) {
            long maxMb = Math.max(1, properties.getMaxFileSizeBytes() / (1024L * 1024L));
            throw new BadRequestException("Image exceeds maximum allowed upload size of " + maxMb + " MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Failed to read uploaded image bytes");
        }

        if (bytes.length > properties.getMaxFileSizeBytes()) {
            throw new BadRequestException("Image exceeds maximum allowed upload size");
        }

        ImageProbe probe = probeAndValidateRasterImage(bytes);
        String ext = MIME_TO_EXT.get(probe.mimeType());
        String fileName = UUID.randomUUID() + "." + ext;
        String storageKey = "venues/" + venueId + "/" + fileName;

        Path targetPath = resolveSafePath(storageKey);
        try {
            Files.createDirectories(targetPath.getParent());
            Files.write(targetPath, bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist uploaded image", ex);
        }

        String accessUrl = "/api/venues/" + venueId + "/media/files/" + fileName;
        return new StoredMediaResult(storageKey, accessUrl, probe.mimeType(), probe.width(), probe.height(), (long) bytes.length);
    }

    @Override
    public void deleteByStorageKey(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            Path target = resolveSafePath(storageKey);
            Files.deleteIfExists(target);
        } catch (BadRequestException | IOException ex) {
            log.warn("Could not delete media file for key {}: {}", storageKey, ex.getMessage());
        }
    }

    @Override
    public Resource loadAsResource(String storageKey) {
        Path file = resolveSafePath(storageKey);
        if (!Files.exists(file) || !Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("Media file not found");
        }
        try {
            Resource resource = new UrlResource(file.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new ResourceNotFoundException("Media file is not readable");
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("Media file not found");
        }
    }

    private Path resolveSafePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..") || storageKey.contains("\\") || storageKey.startsWith("/")) {
            throw new BadRequestException("Invalid media storage key");
        }
        Path resolved = rootLocation.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootLocation)) {
            throw new BadRequestException("Invalid media storage path");
        }
        return resolved;
    }

    private ImageProbe probeAndValidateRasterImage(byte[] bytes) {
        // Reject SVG / XML / HTML payloads explicitly
        String head = new String(bytes, 0, Math.min(bytes.length, 256), java.nio.charset.StandardCharsets.UTF_8).trim().toLowerCase(Locale.ROOT);
        if (head.startsWith("<svg") || head.startsWith("<?xml") || head.startsWith("<!doctype") || head.startsWith("<html")) {
            throw new BadRequestException("SVG and markup files are not permitted. Upload a PNG, JPEG, WEBP, or GIF image.");
        }

        // Check WebP RIFF header if ImageIO does not have a WebP plugin registered
        if (isWebP(bytes)) {
            int[] dims = extractWebPDimensions(bytes);
            validateDimensions(dims != null ? dims[0] : 1, dims != null ? dims[1] : 1);
            return new ImageProbe("image/webp", dims != null ? dims[0] : null, dims != null ? dims[1] : null);
        }

        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (iis == null) {
                throw new BadRequestException("Unsupported or corrupted image file");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new BadRequestException("Unsupported image format. Allowed formats: JPEG, PNG, WEBP, GIF.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                String mime = FORMAT_TO_MIME.get(format);
                if (mime == null) {
                    throw new BadRequestException("Unsupported image format '" + format + "'. Allowed: JPEG, PNG, WEBP, GIF.");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                validateDimensions(width, height);
                return new ImageProbe(mime, width, height);
            } finally {
                reader.dispose();
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new BadRequestException("Invalid or corrupted image file");
        }
    }

    private void validateDimensions(int width, int height) {
        if (width <= 0 || height <= 0 || width > properties.getMaxDimension() || height > properties.getMaxDimension()) {
            throw new BadRequestException("Image dimensions must be between 1x1 and " + properties.getMaxDimension() + "x" + properties.getMaxDimension() + " pixels");
        }
    }

    private boolean isWebP(byte[] b) {
        return b.length >= 16
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private int[] extractWebPDimensions(byte[] b) {
        if (b.length >= 30 && b[12] == 'V' && b[13] == 'P' && b[14] == '8' && b[15] == 'X') {
            int w = 1 + ((b[24] & 0xFF) | ((b[25] & 0xFF) << 8) | ((b[26] & 0xFF) << 16));
            int h = 1 + ((b[27] & 0xFF) | ((b[28] & 0xFF) << 8) | ((b[29] & 0xFF) << 16));
            return new int[]{w, h};
        }
        // VP8 lossy bitstream: frame header starts at byte 20; 0x9D 0x01 0x2A signature at bytes 23..25
        if (b.length >= 30 && b[12] == 'V' && b[13] == 'P' && b[14] == '8' && b[15] == ' '
                && (b[23] & 0xFF) == 0x9D && (b[24] & 0xFF) == 0x01 && (b[25] & 0xFF) == 0x2A) {
            int w = ((b[26] & 0xFF) | ((b[27] & 0xFF) << 8)) & 0x3FFF;
            int h = ((b[28] & 0xFF) | ((b[29] & 0xFF) << 8)) & 0x3FFF;
            return new int[]{w, h};
        }
        // VP8L lossless bitstream: 0x2F signature at byte 20; 14-bit width-1 & height-1 packed at bytes 21..24
        if (b.length >= 25 && b[12] == 'V' && b[13] == 'P' && b[14] == '8' && b[15] == 'L'
                && (b[20] & 0xFF) == 0x2F) {
            int bits = (b[21] & 0xFF) | ((b[22] & 0xFF) << 8) | ((b[23] & 0xFF) << 16) | ((b[24] & 0xFF) << 24);
            int w = (bits & 0x3FFF) + 1;
            int h = ((bits >> 14) & 0x3FFF) + 1;
            return new int[]{w, h};
        }
        return null;
    }

    private record ImageProbe(String mimeType, Integer width, Integer height) {}
}

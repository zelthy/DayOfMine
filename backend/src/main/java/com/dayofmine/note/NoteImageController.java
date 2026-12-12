package com.dayofmine.note;

import com.dayofmine.auth.CurrentUser;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/notes/images")
public class NoteImageController {
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    private final NoteImageRepository images;

    public NoteImageController(NoteImageRepository images) {
        this.images = images;
    }

    public record UploadResponse(String id, String url, String contentType, long size) {}

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public UploadResponse upload(Authentication auth, @RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要上传的图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new MaxUploadSizeExceededException(MAX_IMAGE_BYTES);
        }
        byte[] bytes = file.getBytes();
        String detectedType = detectImageMediaType(bytes);
        if (detectedType == null) {
            throw new IllegalArgumentException("仅支持 PNG、JPG、WebP 或 GIF 图片");
        }
        NoteImage entity = new NoteImage();
        entity.id = UUID.randomUUID().toString();
        entity.userId = CurrentUser.id(auth);
        entity.contentType = detectedType;
        String rawName = file.getOriginalFilename();
        entity.originalName = rawName == null ? "" : rawName.trim().substring(0, Math.min(rawName.trim().length(), 255));
        entity.byteSize = bytes.length;
        entity.content = bytes;
        entity.createdAt = Instant.now();
        images.saveAndFlush(entity);
        return new UploadResponse(entity.id, "/api/v1/notes/images/" + entity.id, entity.contentType, entity.byteSize);
    }

    @GetMapping("/{id}")
    public ResponseEntity<byte[]> get(@PathVariable String id) {
        if (id == null || !id.matches("^[0-9a-fA-F-]{36}$")) {
            return ResponseEntity.notFound().build();
        }
        return images.findById(id)
            .map(img -> ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(img.contentType))
                .body(img.content))
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public Map<String, String> tooLarge() {
        return Map.of("code", "IMAGE_TOO_LARGE", "message", "单张图片不能超过 10 MB");
    }

    private static String detectImageMediaType(byte[] b) {
        if (b == null || b.length < 12) return null;
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
            && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "image/png";
        }
        // JPEG: FF D8 FF
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // GIF: GIF87a / GIF89a
        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8' && (b[4] == '7' || b[4] == '9') && b[5] == 'a') {
            return "image/gif";
        }
        // WebP: RIFF....WEBP
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }
}

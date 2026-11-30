package dev.bum.audit_service.ticketing.explanation.service;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.AttachmentFile;

public final class TicketingExplanationAttachments {

    private static final int LIMIT = 3;
    private static final long MAX_BYTES = 3 * 1024 * 1024L;
    private static final long MAX_PIXELS = 16_000_000L;
    private static final Set<String> IMAGE_FORMATS = Set.of("png", "jpeg");

    private TicketingExplanationAttachments() {
    }

    static List<AttachmentFile> validate(List<MultipartFile> files) {

        if (files == null) return List.of();

        if (files.size() > LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "스크린샷은 최대 3장까지 첨부할 수 있습니다.");
        }

        return files.stream().map(TicketingExplanationAttachments::read).toList();
    }

    private static AttachmentFile read(MultipartFile file) {

        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "스크린샷 한 장의 용량은 3MB 이하여야 합니다.");
        }

        try {
            byte[] content = file.getBytes();

            try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

                if (!readers.hasNext()) throw invalidImage();

                ImageReader reader = readers.next();

                try {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);

                    if (!IMAGE_FORMATS.contains(format)) throw invalidImage();

                    reader.setInput(input, true, true);
                    if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) throw invalidImage();
                    reader.read(0);

                    String name = file.getOriginalFilename();

                    if (name != null) {
                        name = name.replace('\\', '/');
                        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\\p{Cf}]", "").strip();
                    }

                    return new AttachmentFile(imageFileName(name, format), "image/" + format, content);
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException e) {
            throw invalidImage();
        }
    }

    private static ResponseStatusException invalidImage() {

        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 PNG 또는 JPEG 스크린샷을 첨부해주세요.");
    }

    private static String imageFileName(String name, String format) {

        if (name == null || name.isBlank() || name.length() > 150) {
            return "screenshot." + format;
        }

        String lower = name.toLowerCase(Locale.ROOT);

        if (lower.endsWith("." + format) || (format.equals("jpeg") && lower.endsWith(".jpg"))) {
            return name;
        }

        return name + "." + format;
    }

    public static ResponseEntity<byte[]> response(AttachmentFile file) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }
}

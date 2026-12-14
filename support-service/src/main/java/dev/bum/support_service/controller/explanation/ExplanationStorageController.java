package dev.bum.support_service.controller.explanation;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.UUID;

@RestController
@RequestMapping("/internal/explanation-attachments")
@ConditionalOnProperty("app.explanation.storage.root")
public class ExplanationStorageController {

    private static final String TOKEN_HEADER = "X-Explanation-Storage-Token";
    private static final int MAX_BYTES = 3 * 1024 * 1024;

    private final Path root;
    private final byte[] token;

    public ExplanationStorageController(
            @Value("${app.explanation.storage.root}") String root,
            @Value("${app.explanation.storage.token}") String token
    ) {
        if (token.isBlank()) {
            throw new IllegalArgumentException("Explanation storage token is required");
        }
        this.root = Path.of(root).toAbsolutePath().normalize();
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    @PutMapping(value = "/{key}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<Void> store(
            @PathVariable UUID key,
            @RequestHeader(name = TOKEN_HEADER, required = false) String suppliedToken,
            HttpServletRequest request
    ) throws IOException {
        authorize(suppliedToken);
        byte[] content = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (content.length == 0 || content.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid explanation attachment size");
        }
        Files.createDirectories(root);
        Path temporary = Files.createTempFile(root, ".upload-", ".tmp");
        try {
            Files.write(temporary, content);
            Files.move(temporary, root.resolve(key.toString()), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/{key}", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public byte[] read(
            @PathVariable UUID key,
            @RequestHeader(name = TOKEN_HEADER, required = false) String suppliedToken
    ) throws IOException {
        authorize(suppliedToken);
        try {
            return Files.readAllBytes(root.resolve(key.toString()));
        } catch (NoSuchFileException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<Void> delete(
            @PathVariable UUID key,
            @RequestHeader(name = TOKEN_HEADER, required = false) String suppliedToken
    ) throws IOException {
        authorize(suppliedToken);
        Files.deleteIfExists(root.resolve(key.toString()));
        return ResponseEntity.noContent().build();
    }

    private void authorize(String suppliedToken) {
        if (suppliedToken == null || !MessageDigest.isEqual(token, suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }
}

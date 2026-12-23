package io.prouzal.app.media;

import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/v1/admin/courses/{courseId}/lessons/{lessonId}/media")
@PreAuthorize("hasRole('ADMIN')")
public class LessonMediaController {
    private static final long MAX_BYTES = 100L * 1024 * 1024;
    private final LessonRepository lessons;
    private final Path storage;

    public LessonMediaController(LessonRepository lessons, @Value("${prouzal.media.directory:./data/media}") String directory) {
        this.lessons = lessons;
        this.storage = Path.of(directory).toAbsolutePath().normalize();
    }

    @GetMapping
    public List<MediaItem> list(@PathVariable String courseId, @PathVariable String lessonId) throws IOException {
        Path directory = directory(courseId, lessonId);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> validName(path.getFileName().toString()))
                    .map(this::describe).sorted((first, second) -> second.createdAt().compareTo(first.createdAt())).toList();
        }
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MediaItem upload(@PathVariable String courseId, @PathVariable String lessonId,
                            @RequestPart("file") MultipartFile file) throws IOException {
        Path directory = directory(courseId, lessonId);
        if (file.isEmpty() || file.getSize() > MAX_BYTES) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File must be between 1 byte and 100 MB");
        String extension;
        try (var input = file.getInputStream()) { extension = extension(input.readNBytes(16), file.getContentType()); }
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "upload-", ".tmp");
        Path destination = directory.resolve(UUID.randomUUID() + "." + extension);
        try {
            try (var input = file.getInputStream()) { Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING); }
            Files.move(temporary, destination);
        } finally { Files.deleteIfExists(temporary); }
        return describe(destination);
    }

    @GetMapping("/{name}")
    public ResponseEntity<FileSystemResource> get(@PathVariable String courseId, @PathVariable String lessonId,
                                                   @PathVariable String name) throws IOException {
        Path directory = directory(courseId, lessonId);
        if (!validName(name)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path file = directory.resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(mediaType(name)).contentLength(Files.size(file))
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(file));
    }

    private Path directory(String courseId, String lessonId) {
        try { UUID.fromString(courseId); UUID.fromString(lessonId); }
        catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        if (lessons.findByIdAndCourseId(lessonId, courseId).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return storage.resolve(courseId).resolve(lessonId);
    }

    private MediaItem describe(Path path) {
        try { return new MediaItem(path.getFileName().toString(), mediaType(path.getFileName().toString()).toString(), Files.size(path), Files.getLastModifiedTime(path).toInstant()); }
        catch (IOException exception) { throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot read media metadata", exception); }
    }

    private static boolean validName(String name) {
        return name.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webm|awebm|mp4)");
    }

    private static String extension(byte[] header, String contentType) {
        if (header.length >= 3 && (header[0] & 255) == 255 && (header[1] & 255) == 216 && (header[2] & 255) == 255) return "jpg";
        if (header.length >= 8 && Arrays.equals(Arrays.copyOf(header, 8), new byte[]{(byte)137,80,78,71,13,10,26,10})) return "png";
        if (header.length >= 12 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') return "mp4";
        if (header.length >= 4 && (header[0] & 255) == 26 && (header[1] & 255) == 69 && (header[2] & 255) == 223 && (header[3] & 255) == 163) return contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).startsWith("audio/webm") ? "awebm" : "webm";
        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only JPEG, PNG, MP4 and WebM are supported");
    }

    private static MediaType mediaType(String name) {
        if (name.endsWith(".jpg")) return MediaType.IMAGE_JPEG;
        if (name.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (name.endsWith(".awebm")) return MediaType.parseMediaType("audio/webm");
        if (name.endsWith(".webm")) return MediaType.parseMediaType("video/webm");
        return MediaType.parseMediaType("video/mp4");
    }

    public record MediaItem(String name, String contentType, long size, Instant createdAt) {}
}

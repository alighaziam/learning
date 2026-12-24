package io.prouzal.app.media;

import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/courses/{courseId}/lessons/{lessonId}/media")
@PreAuthorize("hasRole('ADMIN')")
public class LessonMediaController {
    private static final long MAX_BYTES = 100L * 1024 * 1024;
    private static final String NAME_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webm|awebm|mp4)";
    private final LessonRepository lessons;
    private final LessonMediaStorage storage;

    public LessonMediaController(LessonRepository lessons, LessonMediaStorage storage) {
        this.lessons = lessons;
        this.storage = storage;
    }

    @GetMapping
    public List<MediaItem> list(@PathVariable String courseId, @PathVariable String lessonId) throws IOException {
        requireLesson(courseId, lessonId);
        return storage.list(courseId, lessonId).stream()
                .map(item -> new MediaItem(item.name(), item.contentType(), item.size(), item.createdAt())).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MediaItem upload(@PathVariable String courseId, @PathVariable String lessonId,
                            @RequestPart("file") MultipartFile file) throws IOException {
        requireLesson(courseId, lessonId);
        if (file.isEmpty() || file.getSize() > MAX_BYTES)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File must be between 1 byte and 100 MB");
        String extension;
        try (var input = file.getInputStream()) { extension = extension(input.readNBytes(16), file.getContentType()); }
        String name = UUID.randomUUID() + "." + extension;
        storage.store(courseId, lessonId, name, file);
        return storage.list(courseId, lessonId).stream().filter(item -> item.name().equals(name)).findFirst()
                .map(item -> new MediaItem(item.name(), item.contentType(), item.size(), item.createdAt()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Uploaded media could not be verified"));
    }

    @GetMapping("/{name}")
    public ResponseEntity<Resource> get(@PathVariable String courseId, @PathVariable String lessonId,
                                        @PathVariable String name) throws IOException {
        requireLesson(courseId, lessonId);
        if (!validName(name)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try {
            LessonMediaStorage.MediaContent media = storage.read(courseId, lessonId, name);
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(media.contentType()))
                    .contentLength(media.size()).cacheControl(CacheControl.noStore())
                    .header("X-Content-Type-Options", "nosniff").body(media.resource());
        } catch (java.nio.file.NoSuchFileException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private void requireLesson(String courseId, String lessonId) {
        try { UUID.fromString(courseId); UUID.fromString(lessonId); }
        catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        if (lessons.findByIdAndCourseId(lessonId, courseId).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private static boolean validName(String name) { return name != null && name.matches(NAME_PATTERN); }

    private static String extension(byte[] header, String contentType) {
        if (header.length >= 3 && (header[0] & 255) == 255 && (header[1] & 255) == 216 && (header[2] & 255) == 255) return "jpg";
        if (header.length >= 8 && Arrays.equals(Arrays.copyOf(header, 8), new byte[]{(byte)137,80,78,71,13,10,26,10})) return "png";
        if (header.length >= 12 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') return "mp4";
        if (header.length >= 4 && (header[0] & 255) == 26 && (header[1] & 255) == 69 && (header[2] & 255) == 223 && (header[3] & 255) == 163)
            return contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).startsWith("audio/webm") ? "awebm" : "webm";
        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only JPEG, PNG, MP4 and WebM are supported");
    }

    public record MediaItem(String name, String contentType, long size, java.time.Instant createdAt) {}
}
package io.prouzal.app.media;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import io.prouzal.content.infrastructure.persistence.specification.LessonSpecifications;
import io.prouzal.learning.application.EnrollmentAccessService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/v1/me/courses/{courseId}/lessons")
public class LearnerLessonController {
    private final EnrollmentAccessService enrollments;
    private final CourseCatalogService courses;
    private final LessonRepository lessons;
    private final Path storage;

    public LearnerLessonController(EnrollmentAccessService enrollments, CourseCatalogService courses,
                                   LessonRepository lessons, @Value("${prouzal.media.directory:./data/media}") String directory) {
        this.enrollments = enrollments;
        this.courses = courses;
        this.lessons = lessons;
        this.storage = Path.of(directory).toAbsolutePath().normalize();
    }

    @GetMapping
    public LessonPage lessons(@PathVariable String courseId, @RequestParam(required = false) String q,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size,
                              JwtAuthenticationToken authentication) {
        requireCourse(courseId, authentication);
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be >= 0 and size between 1 and 100");
        }
        if (q != null && q.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q must be at most 100 characters");
        }
        Page<io.prouzal.content.infrastructure.persistence.entity.LessonEntity> result = lessons.findAll(
                LessonSpecifications.matching(courseId, q, LessonStatus.PUBLISHED),
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "order").and(Sort.by("id"))));
        return new LessonPage(result.getContent().stream()
                .map(lesson -> new Lesson(lesson.getId(), lesson.getTitle(), lesson.getSummary(),
                        lesson.getBody(), lesson.getOrder())).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping("/{lessonId}/media")
    public List<Media> media(@PathVariable String courseId, @PathVariable String lessonId, JwtAuthenticationToken authentication) throws IOException {
        Path directory = directory(courseId, lessonId, authentication);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .map(path -> path.getFileName().toString()).filter(LearnerLessonController::validName)
                    .sorted().map(name -> new Media(name, mediaType(name).toString())).toList();
        }
    }

    @GetMapping("/{lessonId}/media/{name}")
    public ResponseEntity<FileSystemResource> file(@PathVariable String courseId, @PathVariable String lessonId,
                                                    @PathVariable String name, JwtAuthenticationToken authentication) throws IOException {
        Path directory = directory(courseId, lessonId, authentication);
        if (!validName(name)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path file = directory.resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(mediaType(name)).contentLength(Files.size(file))
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(new FileSystemResource(file));
    }

    private Path directory(String courseId, String lessonId, JwtAuthenticationToken authentication) {
        requireCourse(courseId, authentication);
        try { UUID.fromString(lessonId); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        if (lessons.findByIdAndCourseId(lessonId, courseId).filter(lesson -> lesson.getStatus() == LessonStatus.PUBLISHED).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return storage.resolve(courseId).resolve(lessonId);
    }

    private void requireCourse(String courseId, JwtAuthenticationToken authentication) {
        try { UUID.fromString(courseId); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        if (authentication == null || authentication.getToken().getSubject() == null || !courses.isPublished(courseId)
                || !enrollments.canAccess(authentication.getToken().getSubject(), courseId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private static boolean validName(String name) { return name.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webm|awebm|mp4)"); }
    private static MediaType mediaType(String name) {
        if (name.endsWith(".jpg")) return MediaType.IMAGE_JPEG;
        if (name.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (name.endsWith(".awebm")) return MediaType.parseMediaType("audio/webm");
        return MediaType.parseMediaType(name.endsWith(".webm") ? "video/webm" : "video/mp4");
    }
    public record Lesson(String id, String title, String summary, String body, int order) {}
    public record LessonPage(List<Lesson> items, int page, int size, long totalElements, int totalPages) {}
    public record Media(String name, String contentType) {}
}

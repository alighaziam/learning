package io.prouzal.app.media;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import io.prouzal.content.infrastructure.persistence.specification.LessonSpecifications;
import io.prouzal.learning.application.EnrollmentAccessService;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/courses/{courseId}/lessons")
public class LearnerLessonController {
    private static final String NAME_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webm|awebm|mp4)";
    private final EnrollmentAccessService enrollments;
    private final CourseCatalogService courses;
    private final LessonRepository lessons;
    private final LessonMediaStorage storage;

    public LearnerLessonController(EnrollmentAccessService enrollments, CourseCatalogService courses,
                                   LessonRepository lessons, LessonMediaStorage storage) {
        this.enrollments = enrollments;
        this.courses = courses;
        this.lessons = lessons;
        this.storage = storage;
    }

    @GetMapping
    public LessonPage lessons(@PathVariable String courseId, @RequestParam(required = false) String q,
                              @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
                              JwtAuthenticationToken authentication) {
        requireCourse(courseId, authentication);
        if (page < 0 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be >= 0 and size between 1 and 100");
        if (q != null && q.length() > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q must be at most 100 characters");
        Page<io.prouzal.content.infrastructure.persistence.entity.LessonEntity> result = lessons.findAll(
                LessonSpecifications.matching(courseId, q, LessonStatus.PUBLISHED),
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "order").and(Sort.by("id"))));
        return new LessonPage(result.getContent().stream()
                .map(lesson -> new Lesson(lesson.getId(), lesson.getTitle(), lesson.getSummary(), lesson.getBody(), lesson.getOrder())).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping("/{lessonId}/media")
    public List<Media> media(@PathVariable String courseId, @PathVariable String lessonId,
                             JwtAuthenticationToken authentication) throws IOException {
        requirePublishedLesson(courseId, lessonId, authentication);
        return storage.list(courseId, lessonId).stream().map(item -> new Media(item.name(), item.contentType())).toList();
    }

    @GetMapping("/{lessonId}/media/{name}")
    public ResponseEntity<Resource> file(@PathVariable String courseId, @PathVariable String lessonId,
                                         @PathVariable String name, JwtAuthenticationToken authentication) throws IOException {
        requirePublishedLesson(courseId, lessonId, authentication);
        if (name == null || !name.matches(NAME_PATTERN)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try {
            LessonMediaStorage.MediaContent media = storage.read(courseId, lessonId, name);
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(media.contentType()))
                    .contentLength(media.size()).cacheControl(CacheControl.noStore())
                    .header("X-Content-Type-Options", "nosniff").body(media.resource());
        } catch (java.nio.file.NoSuchFileException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private void requirePublishedLesson(String courseId, String lessonId, JwtAuthenticationToken authentication) {
        requireCourse(courseId, authentication);
        try { UUID.fromString(lessonId); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        if (lessons.findByIdAndCourseId(lessonId, courseId)
                .filter(lesson -> lesson.getStatus() == LessonStatus.PUBLISHED).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private void requireCourse(String courseId, JwtAuthenticationToken authentication) {
        try { UUID.fromString(courseId); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
        if (authentication == null || authentication.getToken().getSubject() == null || !courses.isPublished(courseId)
                || !enrollments.canAccess(authentication.getToken().getSubject(), courseId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    public record Lesson(String id, String title, String summary, String body, int order) {}
    public record LessonPage(List<Lesson> items, int page, int size, long totalElements, int totalPages) {}
    public record Media(String name, String contentType) {}
}
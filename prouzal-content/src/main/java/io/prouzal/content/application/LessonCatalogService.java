package io.prouzal.content.application;

import io.prouzal.content.api.dto.*;
import io.prouzal.content.application.port.CourseLookup;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.entity.LessonEntity;
import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import io.prouzal.content.infrastructure.persistence.specification.LessonSpecifications;
import io.prouzal.kernel.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@Service
public class LessonCatalogService {
    private static final Set<String> SORTS =
            Set.of("title", "slug", "order", "status", "createdAt", "updatedAt");

    private final LessonRepository repository;
    private final CourseLookup courses;
    private final Clock clock;
    private final OutboxService outbox;

    @Autowired
    public LessonCatalogService(LessonRepository repository, CourseLookup courses, OutboxService outbox) {
        this(repository, courses, Clock.systemUTC(), outbox);
    }

    LessonCatalogService(LessonRepository repository, CourseLookup courses) {
        this(repository, courses, Clock.systemUTC(), null);
    }

    LessonCatalogService(LessonRepository repository, CourseLookup courses, Clock clock) {
        this(repository, courses, clock, null);
    }

    LessonCatalogService(LessonRepository repository, CourseLookup courses, Clock clock, OutboxService outbox) {
        this.repository = repository;
        this.courses = courses;
        this.clock = clock;
        this.outbox = outbox;
    }

    @Transactional(readOnly = true)
    public LessonPageResponse search(String courseId, String q, LessonStatus status, int page, int size,
                                     String sort, Sort.Direction direction) {
        requireCourse(courseId);
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be >= 0 and size between 1 and 100");
        }
        if (!SORTS.contains(sort)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported sort field");
        }
        var result = repository.findAll(LessonSpecifications.matching(courseId, q, status),
                PageRequest.of(page, size, Sort.by(direction, sort).and(Sort.by("id"))));
        return new LessonPageResponse(result.getContent().stream().map(this::response).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public LessonPageResponse searchPublished(String courseId, String q, int page, int size) {
        return search(courseId, q, LessonStatus.PUBLISHED, page, size, "order", Sort.Direction.ASC);
    }

    @Transactional(readOnly = true)
    public LessonResponse get(String courseId, String id) {
        return response(find(courseId, id));
    }

    @Transactional
    public LessonResponse create(String courseId, LessonRequest request) {
        requireCourse(courseId);
        if (repository.existsByCourseIdAndSlug(courseId, request.slug())
                || repository.existsByCourseIdAndOrder(courseId, request.order())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lesson slug or order already exists");
        }
        try {
            LessonEntity saved = repository.saveAndFlush(new LessonEntity(courseId, request.title().trim(),
                    request.slug(), normalize(request.summary()), normalize(request.body()),
                    request.order(), clock.instant()));
            recordEvent(saved, "lesson.created");
            return response(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lesson slug or order already exists", ex);
        }
    }

    @Transactional
    public LessonResponse update(String courseId, String id, LessonRequest request) {
        var lesson = find(courseId, id);
        if (repository.existsByCourseIdAndSlugAndIdNot(courseId, request.slug(), id)
                || repository.existsByCourseIdAndOrderAndIdNot(courseId, request.order(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lesson slug or order already exists");
        }
        try {
            lesson.update(request.title().trim(), request.slug(), normalize(request.summary()),
                    normalize(request.body()), request.order(), clock.instant());
            LessonEntity saved = repository.saveAndFlush(lesson);
            recordEvent(saved, "lesson.updated");
            return response(saved);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lesson slug or order already exists", ex);
        }
    }

    @Transactional
    public LessonResponse changeStatus(String courseId, String id, LessonStatus status) {
        var lesson = find(courseId, id);
        try {
            lesson.changeStatus(status, clock.instant());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
        LessonEntity saved = repository.save(lesson);
        recordEvent(saved, eventForStatus(status));
        return response(saved);
    }

    @Transactional
    public void archive(String courseId, String id) {
        var lesson = find(courseId, id);
        lesson.changeStatus(LessonStatus.ARCHIVED, clock.instant());
        LessonEntity saved = repository.save(lesson);
        recordEvent(saved, "lesson.archived");
    }

    @Transactional(readOnly = true)
    public boolean isPublished(String courseId, String lessonId) {
        return repository.findByIdAndCourseId(lessonId, courseId)
                .map(lesson -> lesson.getStatus() == LessonStatus.PUBLISHED).orElse(false);
    }

    @Transactional(readOnly = true)
    public Set<String> publishedLessonIds(String courseId) {
        requireCourse(courseId);
        return repository.findAllByCourseIdAndStatusOrderByOrderAsc(courseId, LessonStatus.PUBLISHED)
                .stream().map(LessonEntity::getId)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Transactional(readOnly = true)
    public Map<String, Set<String>> publishedLessonIds(Collection<String> courseIds) {
        if (courseIds == null || courseIds.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<String>> result = new LinkedHashMap<>();
        courseIds.forEach(courseId -> result.put(courseId, new LinkedHashSet<>()));
        repository.findAllByCourseIdInAndStatusOrderByCourseIdAscOrderAsc(courseIds, LessonStatus.PUBLISHED)
                .forEach(lesson -> result.computeIfAbsent(lesson.getCourseId(), ignored -> new LinkedHashSet<>())
                        .add(lesson.getId()));
        Map<String, Set<String>> immutable = new LinkedHashMap<>();
        result.forEach((courseId, ids) -> immutable.put(courseId, Set.copyOf(ids)));
        return Map.copyOf(immutable);
    }

    private String eventForStatus(LessonStatus status) {
        return switch (status) {
            case PUBLISHED -> "lesson.published";
            case ARCHIVED -> "lesson.archived";
            case DRAFT -> "lesson.status.changed";
        };
    }

    private void recordEvent(LessonEntity lesson, String eventType) {
        if (outbox == null) {
            return;
        }
        outbox.append("LESSON", lesson.getId(), eventType, "{}");
    }

    private void requireCourse(String id) {
        if (id == null || id.isBlank() || !courses.exists(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found");
        }
    }

    private LessonEntity find(String courseId, String id) {
        requireCourse(courseId);
        return repository.findByIdAndCourseId(id, courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lesson not found"));
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private LessonResponse response(LessonEntity lesson) {
        return new LessonResponse(lesson.getId(), lesson.getCourseId(), lesson.getTitle(), lesson.getSlug(),
                lesson.getSummary(), lesson.getBody(), lesson.getOrder(), lesson.getStatus(),
                lesson.getCreatedAt(), lesson.getUpdatedAt(), lesson.getVersion());
    }
}

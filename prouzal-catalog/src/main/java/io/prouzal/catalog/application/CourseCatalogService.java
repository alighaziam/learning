package io.prouzal.catalog.application;

import io.prouzal.catalog.api.dto.CoursePageResponse;
import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import io.prouzal.catalog.infrastructure.persistence.repository.CourseRepository;
import io.prouzal.catalog.infrastructure.persistence.specification.CourseSpecifications;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.Set;

@Service
public class CourseCatalogService {

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("title", "slug", "status", "createdAt", "updatedAt");

    private final CourseRepository repository;
    private final Clock clock;

    @Autowired
    public CourseCatalogService(CourseRepository repository) {
        this(repository, Clock.systemUTC());
    }

    CourseCatalogService(CourseRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CoursePageResponse search(String query, CourseStatus status, int page, int size,
                                     String sortField, Sort.Direction direction) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Page must be non-negative and size must be between 1 and 100");
        }
        if (!ALLOWED_SORT_FIELDS.contains(sortField)) {
            throw new IllegalArgumentException("Unsupported sort field: " + sortField);
        }
        Sort sort = Sort.by(direction, sortField).and(Sort.by(Sort.Direction.ASC, "id"));
        Page<CourseEntity> result = repository.findAll(
                CourseSpecifications.matchingText(query).and(CourseSpecifications.hasStatus(status)),
                PageRequest.of(page, size, sort));
        return new CoursePageResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public boolean isPublished(String id) {
        return repository.findById(id).map(course -> course.getStatus() == CourseStatus.PUBLISHED).orElse(false);
    }

    @Transactional(readOnly = true)
    public CourseResponse get(String id) {
        return toResponse(findCourse(id));
    }

    @Transactional
    public CourseResponse create(String title, String slug, String summary) {
        if (repository.existsBySlug(slug)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course slug already exists");
        }
        return toResponse(repository.save(new CourseEntity(title.trim(), slug, normalize(summary), clock.instant())));
    }

    @Transactional
    public CourseResponse update(String id, String title, String slug, String summary) {
        CourseEntity course = findCourse(id);
        if (repository.existsBySlugAndIdNot(slug, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course slug already exists");
        }
        try {
            course.update(title.trim(), slug, normalize(summary), clock.instant());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
        return toResponse(repository.save(course));
    }

    @Transactional
    public CourseResponse changeStatus(String id, CourseStatus status) {
        CourseEntity course = findCourse(id);
        try {
            course.changeStatus(status, clock.instant());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
        return toResponse(repository.save(course));
    }

    @Transactional
    public void archive(String id) {
        CourseEntity course = findCourse(id);
        course.changeStatus(CourseStatus.ARCHIVED, clock.instant());
        repository.save(course);
    }

    private CourseEntity findCourse(String id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private CourseResponse toResponse(CourseEntity course) {
        return new CourseResponse(course.getId(), course.getTitle(), course.getSlug(),
                course.getSummary(), course.getStatus(), course.getCreatedAt(),
                course.getUpdatedAt(), course.getVersion());
    }
}

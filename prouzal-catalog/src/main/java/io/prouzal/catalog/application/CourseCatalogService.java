package io.prouzal.catalog.application;

import io.prouzal.catalog.api.dto.CoursePageResponse;
import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import io.prouzal.catalog.infrastructure.persistence.repository.CourseRepository;
import io.prouzal.catalog.infrastructure.persistence.specification.CourseSpecifications;
import io.prouzal.kernel.audit.AuditService;
import io.prouzal.kernel.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
public class CourseCatalogService {

    private static final int ORACLE_IN_LIMIT = 900;
    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("title", "slug", "status", "createdAt", "updatedAt");

    private final CourseRepository repository;
    private final Clock clock;
    private final OutboxService outbox;
    private final AuditService audit;

    @Autowired
    public CourseCatalogService(CourseRepository repository, OutboxService outbox, AuditService audit) {
        this(repository, Clock.systemUTC(), outbox, audit);
    }

    CourseCatalogService(CourseRepository repository, Clock clock) {
        this(repository, clock, null, null);
    }

    CourseCatalogService(CourseRepository repository, Clock clock, OutboxService outbox, AuditService audit) {
        this.repository = repository;
        this.clock = clock;
        this.outbox = outbox;
        this.audit = audit;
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
    public List<CourseResponse> findSummariesByIds(Collection<String> ids, String titleQuery) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<String> distinctIds = ids.stream().distinct().toList();
        List<CourseResponse> summaries = new ArrayList<>();
        for (int start = 0; start < distinctIds.size(); start += ORACLE_IN_LIMIT) {
            List<String> batch = distinctIds.subList(start,
                    Math.min(start + ORACLE_IN_LIMIT, distinctIds.size()));
            summaries.addAll(repository.findAll(CourseSpecifications.withIdsAndTitle(batch, titleQuery),
                    Sort.by("id")).stream().map(this::toResponse).toList());
        }
        summaries.sort(Comparator.comparing(CourseResponse::id));
        return List.copyOf(summaries);
    }

    @Transactional(readOnly = true)
    public boolean isPublished(String id) {
        return repository.findById(id).map(course -> course.getStatus() == CourseStatus.PUBLISHED).orElse(false);
    }

    @Transactional(readOnly = true)
    public CoursePageResponse searchPublished(String query, int page, int size) {
        return search(query, CourseStatus.PUBLISHED, page, size, "title", Sort.Direction.ASC);
    }

    @Transactional(readOnly = true)
    public CourseResponse getPublished(String id) {
        CourseEntity course = findCourse(id);
        if (course.getStatus() != CourseStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Published course not found");
        }
        return toResponse(course);
    }

    @Transactional(readOnly = true)
    public CourseResponse get(String id) {
        return toResponse(findCourse(id));
    }

    @Transactional
    public CourseResponse create(String title, String slug, String summary, String actorSubject) {
        if (repository.existsBySlug(slug)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course slug already exists");
        }
        CourseEntity saved = repository.save(new CourseEntity(title.trim(), slug, normalize(summary), clock.instant()));
        recordEvent(saved, "course.created");
        recordAudit(actorSubject, "COURSE_CREATED", saved, null, saved.getStatus());
        return toResponse(saved);
    }

    @Transactional
    public CourseResponse update(String id, String title, String slug, String summary, String actorSubject) {
        CourseEntity course = findCourse(id);
        if (repository.existsBySlugAndIdNot(slug, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course slug already exists");
        }
        try {
            course.update(title.trim(), slug, normalize(summary), clock.instant());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
        CourseEntity saved = repository.save(course);
        recordEvent(saved, "course.updated");
        recordAudit(actorSubject, "COURSE_UPDATED", saved, null, null);
        return toResponse(saved);
    }

    @Transactional
    public CourseResponse changeStatus(String id, CourseStatus status, String actorSubject) {
        CourseEntity course = findCourse(id);
        CourseStatus previous = course.getStatus();
        try {
            course.changeStatus(status, clock.instant());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
        CourseEntity saved = repository.save(course);
        recordEvent(saved, status == CourseStatus.PUBLISHED ? "course.published"
                : status == CourseStatus.ARCHIVED ? "course.archived" : "course.status.changed");
        recordAudit(actorSubject, "COURSE_STATUS_CHANGED", saved, previous, saved.getStatus());
        return toResponse(saved);
    }

    @Transactional
    public void archive(String id, String actorSubject) {
        CourseEntity course = findCourse(id);
        CourseStatus previous = course.getStatus();
        course.changeStatus(CourseStatus.ARCHIVED, clock.instant());
        CourseEntity saved = repository.save(course);
        recordEvent(saved, "course.archived");
        recordAudit(actorSubject, "COURSE_ARCHIVED", saved, previous, saved.getStatus());
    }

    private void recordEvent(CourseEntity course, String eventType) {
        if (outbox != null) {
            outbox.append("COURSE", course.getId(), eventType,
                    "{\\"courseId\\":\\"" + course.getId() + "\\"}");
        }
    }

    private void recordAudit(String actorSubject, String action, CourseEntity course,
                             CourseStatus from, CourseStatus to) {
        if (audit != null) {
            String details = from == null && to == null ? null
                    : "from=" + (from == null ? "NONE" : from.name()) + ";to=" + (to == null ? "NONE" : to.name());
            audit.record(actorSubject, action, "COURSE", course.getId(), "SUCCESS", null, details);
        }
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

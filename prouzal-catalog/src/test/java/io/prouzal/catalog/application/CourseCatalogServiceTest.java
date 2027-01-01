package io.prouzal.catalog.application;

import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import io.prouzal.catalog.infrastructure.persistence.repository.CourseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CourseCatalogServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private CourseRepository repository;
    private CourseCatalogService service;

    @BeforeEach
    void setUp() {
        repository = mock(CourseRepository.class);
        service = new CourseCatalogService(repository,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void searchesWithRequestedFiltersAndReturnsPageMetadata() {
        var course = new CourseEntity("Java", "java", "Basics", NOW);
        var page = new PageImpl<>(List.of(course), PageRequest.of(1, 10), 11);
        when(repository.findAll(any(Specification.class), any(PageRequest.class))).thenReturn(page);

        var result = service.search("java", CourseStatus.PUBLISHED, 1, 10,
                "title", Sort.Direction.ASC);

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().get(0).title()).isEqualTo("Java");
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.totalElements()).isEqualTo(11);
        assertThat(result.totalPages()).isEqualTo(2);
        verify(repository).findAll(any(Specification.class), any(PageRequest.class));
    }

    @Test
    void rejectsInvalidPageAndSizeBeforeRepositoryAccess() {
        assertThatThrownBy(() -> service.search(null, null, -1, 10,
                "title", Sort.Direction.ASC)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(null, null, 0, 101,
                "title", Sort.Direction.ASC)).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void rejectsUnsupportedSortFieldBeforeRepositoryAccess() {
        assertThatThrownBy(() -> service.search(null, null, 0, 10,
                "internalSql", Sort.Direction.ASC))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported sort field");

        verifyNoInteractions(repository);
    }

    @Test
    void returnsEmptySummariesWithoutQueryForEmptyIdentifiers() {
        assertThat(service.findSummariesByIds(List.of(), null)).isEmpty();
        assertThat(service.findSummariesByIds(null, null)).isEmpty();

        verifyNoInteractions(repository);
    }

    @Test
    void checksPublishedStateWithoutExposingMissingCourseAsError() {
        var published = new CourseEntity("Java", "java", null, NOW);
        published.changeStatus(CourseStatus.PUBLISHED, NOW);
        when(repository.findById("published")).thenReturn(Optional.of(published));
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThat(service.isPublished("published")).isTrue();
        assertThat(service.isPublished("missing")).isFalse();
    }

    @Test
    void publishedCatalogHidesDraftCoursesAndReturnsOnlyPublishedDetails() {
        var published = new CourseEntity("Java", "java", "Basics", NOW);
        published.changeStatus(CourseStatus.PUBLISHED, NOW);
        var draft = new CourseEntity("Draft", "draft", null, NOW);
        when(repository.findById("published")).thenReturn(Optional.of(published));
        when(repository.findById("draft")).thenReturn(Optional.of(draft));
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThat(service.getPublished("published").title()).isEqualTo("Java");
        assertThatThrownBy(() -> service.getPublished("draft"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThatThrownBy(() -> service.getPublished("missing"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void createsCourseWithNormalizedFieldsAndFixedClock() {
        when(repository.existsBySlug("java")).thenReturn(false);
        when(repository.save(any(CourseEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(" Java ", "java", "  Fundamentals  ", "admin");

        assertThat(result.title()).isEqualTo("Java");
        assertThat(result.slug()).isEqualTo("java");
        assertThat(result.summary()).isEqualTo("Fundamentals");
        assertThat(result.status()).isEqualTo(CourseStatus.DRAFT);
        assertThat(result.createdAt()).isEqualTo(NOW);
        assertThat(result.updatedAt()).isEqualTo(NOW);
        verify(repository).existsBySlug("java");
        verify(repository).save(any(CourseEntity.class));
    }

    @Test
    void rejectsDuplicateSlugOnCreate() {
        when(repository.existsBySlug("java")).thenReturn(true);

        assertThatThrownBy(() -> service.create("Java", "java", null, "admin"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(repository, never()).save(any(CourseEntity.class));
    }

    @Test
    void returnsNotFoundWhenGettingUnknownCourse() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("missing"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void preventsEditingArchivedCourse() {
        var archived = new CourseEntity("Java", "java", null, NOW);
        archived.changeStatus(CourseStatus.ARCHIVED, NOW);
        when(repository.findById("course-1")).thenReturn(Optional.of(archived));

        assertThatThrownBy(() -> service.update("course-1", "Updated", "updated", null, "admin"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(repository, never()).save(any(CourseEntity.class));
    }
}

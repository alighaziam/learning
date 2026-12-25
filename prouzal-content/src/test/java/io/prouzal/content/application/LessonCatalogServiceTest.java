package io.prouzal.content.application;

import io.prouzal.content.api.dto.LessonRequest;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.entity.LessonEntity;
import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import io.prouzal.content.application.port.CourseLookup;
import io.prouzal.kernel.outbox.OutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LessonCatalogServiceTest {
    @Mock private LessonRepository repository;
    @Mock private CourseLookup courses;
    @Mock private OutboxService outbox;

    private LessonCatalogService service;

    @BeforeEach
    void setUp() {
        service = new LessonCatalogService(repository, courses,
                Clock.fixed(Instant.parse("2026-12-24T10:00:00Z"), ZoneOffset.UTC), outbox);
        when(courses.exists("course-1")).thenReturn(true);
    }

    @Test
    void createsLessonAndAppendsMetadataOnlyOutboxEventInSameUseCase() {
        when(repository.saveAndFlush(any(LessonEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create("course-1",
                new LessonRequest("Introduction", "introduction", "Summary", "Lesson body", 1));

        assertThat(response.status()).isEqualTo(LessonStatus.DRAFT);
        verify(outbox).append(eq("LESSON"), eq(response.id()), eq("lesson.created"), eq("{}"));
    }

    @Test
    void publishingLessonAppendsPublishedLifecycleEvent() {
        LessonEntity lesson = new LessonEntity("course-1", "Introduction", "introduction",
                null, "Body", 1, Instant.parse("2026-12-01T10:00:00Z"));
        when(repository.findByIdAndCourseId(lesson.getId(), "course-1")).thenReturn(Optional.of(lesson));
        when(repository.save(any(LessonEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.changeStatus("course-1", lesson.getId(), LessonStatus.PUBLISHED);

        assertThat(response.status()).isEqualTo(LessonStatus.PUBLISHED);
        verify(outbox).append("LESSON", lesson.getId(), "lesson.published", "{}");
    }

    @Test
    void learnerSearchIsAlwaysLimitedToPublishedLessonsAndStableOrder() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        var result = service.searchPublished("course-1", "algebra", 0, 10);

        assertThat(result.items()).isEmpty();
        verify(repository).findAll(any(Specification.class), eq(PageRequest.of(0, 10,
                Sort.by(Sort.Direction.ASC, "order").and(Sort.by("id")))));
    }
}

package io.prouzal.catalog.application;

import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import io.prouzal.catalog.infrastructure.persistence.repository.CourseRepository;
import io.prouzal.kernel.audit.AuditService;
import io.prouzal.kernel.outbox.OutboxService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CourseCatalogAuditTest {

    private static final Instant NOW = Instant.parse("2027-01-01T05:00:00Z");

    @Test
    void recordsCourseCreationAuditInSameServiceTransaction() {
        CourseRepository repository = mock(CourseRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        AuditService audit = mock(AuditService.class);
        when(repository.existsBySlug("java")).thenReturn(false);
        when(repository.save(any(CourseEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CourseCatalogService service = new CourseCatalogService(repository,
                Clock.fixed(NOW, ZoneOffset.UTC), outbox, audit);

        service.create("Java", "java", "Fundamentals", "admin-subject");

        verify(audit).record(eq("admin-subject"), eq("COURSE_CREATED"), eq("COURSE"),
                anyString(), eq("SUCCESS"), isNull(), eq("from=NONE;to=DRAFT"));
        verify(outbox).append(eq("COURSE"), anyString(), eq("course.created"), anyString());
    }

    @Test
    void recordsPreviousAndNewStatusForCoursePublication() {
        CourseRepository repository = mock(CourseRepository.class);
        AuditService audit = mock(AuditService.class);
        CourseEntity draft = new CourseEntity("Java", "java", null, NOW);
        when(repository.findById("course-1")).thenReturn(Optional.of(draft));
        when(repository.save(any(CourseEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CourseCatalogService service = new CourseCatalogService(repository,
                Clock.fixed(NOW, ZoneOffset.UTC), null, audit);

        service.changeStatus("course-1", CourseStatus.PUBLISHED, "admin-subject");

        verify(audit).record("admin-subject", "COURSE_STATUS_CHANGED", "COURSE",
                draft.getId(), "SUCCESS", null, "from=DRAFT;to=PUBLISHED");
    }

    @Test
    void doesNotWriteAuditWhenCourseMutationFails() {
        CourseRepository repository = mock(CourseRepository.class);
        AuditService audit = mock(AuditService.class);
        CourseEntity archived = new CourseEntity("Java", "java", null, NOW);
        archived.changeStatus(CourseStatus.ARCHIVED, NOW);
        when(repository.findById("course-1")).thenReturn(Optional.of(archived));

        CourseCatalogService service = new CourseCatalogService(repository,
                Clock.fixed(NOW, ZoneOffset.UTC), null, audit);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> service.changeStatus("course-1", CourseStatus.PUBLISHED, "admin-subject"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);

        verifyNoInteractions(audit);
        verify(repository, never()).save(any(CourseEntity.class));
    }
}

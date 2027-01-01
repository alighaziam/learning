package io.prouzal.app.admin;

import io.prouzal.kernel.audit.AuditEventEntity;
import io.prouzal.kernel.audit.AuditQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminAuditControllerTest {

    private final AuditQueryService queries = mock(AuditQueryService.class);
    private final AdminAuditController controller = new AdminAuditController(queries);

    @Test
    void searchesAuditEventsWithExactFiltersAndStableServerPagination() {
        Instant occurredAt = Instant.parse("2027-01-01T00:00:00Z");
        var event = AuditEventEntity.create("admin-1", "COURSE_STATUS_CHANGED", "COURSE",
                "course-1", "SUCCESS", "request-1", "from=DRAFT;to=PUBLISHED", occurredAt);
        var expected = new PageImpl<>(List.of(event), PageRequest.of(1, 10,
                Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by("id"))), 11);
        when(queries.search(any(AuditQueryService.Filter.class), any())).thenReturn(expected);

        var result = controller.search("admin-1", "COURSE_STATUS_CHANGED", "COURSE", "course-1",
                "SUCCESS", "request-1", occurredAt.minusSeconds(60), occurredAt.plusSeconds(60),
                1, 10, "occurredAt", Sort.Direction.DESC);

        assertThat(result.getContent()).singleElement().satisfies(item -> {
            assertThat(item.actorSubject()).isEqualTo("admin-1");
            assertThat(item.entityId()).isEqualTo("course-1");
            assertThat(item.details()).isEqualTo("from=DRAFT;to=PUBLISHED");
        });
        verify(queries).search(new AuditQueryService.Filter("admin-1", "COURSE_STATUS_CHANGED", "COURSE",
                "course-1", "SUCCESS", "request-1", occurredAt.minusSeconds(60), occurredAt.plusSeconds(60)),
                PageRequest.of(1, 10, Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by("id"))));
    }

    @Test
    void rejectsUnsupportedSortAndInvalidDateRangeBeforeQuerying() {
        Instant from = Instant.parse("2027-01-02T00:00:00Z");
        Instant to = Instant.parse("2027-01-01T00:00:00Z");

        assertThatThrownBy(() -> controller.search(null, null, null, null, null, null,
                null, null, 0, 20, "details", Sort.Direction.DESC))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> controller.search(null, null, null, null, null, null,
                from, to, 0, 20, "occurredAt", Sort.Direction.DESC))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(queries);
    }

    @Test
    void requiresAdminRoleAndMethodValidation() {
        assertThat(AdminAuditController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
        assertThat(AdminAuditController.class.getAnnotation(Validated.class)).isNotNull();
    }
}

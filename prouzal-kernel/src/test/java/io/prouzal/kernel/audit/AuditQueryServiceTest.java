package io.prouzal.kernel.audit;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuditQueryServiceTest {

    @Test
    void delegatesFilteredSearchToRepositoryWithTheRequestedPageable() {
        AuditEventRepository repository = mock(AuditEventRepository.class);
        AuditQueryService service = new AuditQueryService(repository);
        var pageable = PageRequest.of(2, 25, Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by("id")));
        var expected = new PageImpl<>(List.of(AuditEventEntity.create("admin", "COURSE_STATUS_CHANGED",
                "COURSE", "course-1", "SUCCESS", "request-1", "from=DRAFT;to=PUBLISHED",
                Instant.parse("2027-01-01T00:00:00Z"))), pageable, 51);
        when(repository.findAll(any(Specification.class), eq(pageable))).thenReturn(expected);

        var filter = new AuditQueryService.Filter("admin", "COURSE_STATUS_CHANGED", "COURSE",
                "course-1", "SUCCESS", "request-1", Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2027-01-02T00:00:00Z"));
        Page<AuditEventEntity> result = service.search(filter, pageable);

        assertThat(result).isSameAs(expected);
        verify(repository).findAll(any(Specification.class), eq(pageable));
        verifyNoMoreInteractions(repository);
    }

    @Test
    void supportsAnUnfilteredReadOnlyPage() {
        AuditEventRepository repository = mock(AuditEventRepository.class);
        AuditQueryService service = new AuditQueryService(repository);
        var pageable = PageRequest.of(0, 20);
        when(repository.findAll(any(Specification.class), eq(pageable))).thenReturn(Page.empty(pageable));

        assertThat(service.search(new AuditQueryService.Filter(null, null, null, null,
                null, null, null, null), pageable)).isEmpty();
    }
}

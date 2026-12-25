package io.prouzal.billing.application;

import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminInvoiceQueryServiceTest {

    private InvoiceRepository invoices;
    private AdminInvoiceQueryService service;

    @BeforeEach
    void setUp() {
        invoices = mock(InvoiceRepository.class);
        service = new AdminInvoiceQueryService(invoices);
    }

    @Test
    void mapsAdminInvoiceRowsAndUsesStableNewestFirstPagination() {
        Instant createdAt = Instant.parse("2026-12-25T10:00:00Z");
        InvoiceEntity invoice = InvoiceEntity.draft("learner-1", "course-1",
                "Course tuition", new BigDecimal("250.00"), "EUR", createdAt);
        invoice.issue(createdAt.plusSeconds(5));
        when(invoices.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));

        var result = service.search(2, 25, InvoiceStatus.ISSUED, "TUITION");

        assertThat(result.getContent()).singleElement().satisfies(row -> {
            assertThat(row.id()).isEqualTo(invoice.getId());
            assertThat(row.invoiceNumber()).isEqualTo(invoice.getInvoiceNumber());
            assertThat(row.learnerSubject()).isEqualTo("learner-1");
            assertThat(row.courseId()).isEqualTo("course-1");
            assertThat(row.amount()).isEqualByComparingTo("250.00");
            assertThat(row.currency()).isEqualTo("EUR");
            assertThat(row.status()).isEqualTo(InvoiceStatus.ISSUED);
            assertThat(row.createdAt()).isEqualTo(createdAt);
        });

        var pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(invoices).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(25);
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(org.springframework.data.domain.Sort.Direction.DESC);
        assertThat(pageable.getValue().getSort().getOrderFor("id").getDirection())
                .isEqualTo(org.springframework.data.domain.Sort.Direction.ASC);
    }

    @Test
    void allowsSearchWithoutOptionalStatusOrQuery() {
        when(invoices.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        var result = service.search(0, 20, null, " ");

        assertThat(result.getContent()).isEmpty();
        verify(invoices).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void rejectsNegativePageAndInvalidPageSizesBeforeRepositoryAccess() {
        assertThatThrownBy(() -> service.search(-1, 20, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(0, 0, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(0, 101, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(invoices);
    }
}

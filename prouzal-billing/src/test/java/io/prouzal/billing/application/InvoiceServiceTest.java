package io.prouzal.billing.application;

import io.prouzal.billing.api.dto.CreateInvoiceRequest;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import io.prouzal.kernel.outbox.OutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InvoiceServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:15:30Z");

    private InvoiceRepository invoices;
    private OutboxService outbox;
    private InvoiceService service;

    @BeforeEach
    void setUp() {
        invoices = mock(InvoiceRepository.class);
        outbox = mock(OutboxService.class);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new InvoiceService(invoices, clock, outbox);
    }

    @Test
    void createsDraftInvoiceAndRecordsOutboxEvent() {
        when(invoices.save(any(InvoiceEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(new CreateInvoiceRequest(
                "learner-1", "course-1", "Course fee", new BigDecimal("125.5000"), "EUR"));

        assertThat(response.status()).isEqualTo(InvoiceStatus.DRAFT);
        assertThat(response.amount()).isEqualByComparingTo("125.5000");
        assertThat(response.currency()).isEqualTo("EUR");
        assertThat(response.createdAt()).isEqualTo(NOW);
        assertThat(response.id()).isNotBlank();
        assertThat(response.invoiceNumber()).startsWith("PR-");
        verify(outbox).append(eq("INVOICE"), eq(response.id()), eq("invoice.created"), contains("\"currency\":\"EUR\""));
    }

    @Test
    void serializesOutboxPayloadAsValidJsonForSpecialCharacters() throws Exception {
        when(invoices.save(any(InvoiceEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        String unusualCourseId = "course-\\\"\\\\-id";

        var response = service.create(new CreateInvoiceRequest(
                "learner-1", unusualCourseId, "Course fee", new BigDecimal("10.00"), "EUR"));

        var payload = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(outbox).append(eq("INVOICE"), eq(response.id()), eq("invoice.created"), payload.capture());
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(payload.getValue());
        assertThat(json.path("courseId").asText()).isEqualTo(unusualCourseId);
        assertThat(json.path("amount").asText()).isEqualTo("10.00");
        assertThat(json.path("currency").asText()).isEqualTo("EUR");
    }

    @Test
    void issuesOnlyExistingDraftInvoiceAndRecordsEvent() {
        InvoiceEntity invoice = invoice();
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        var response = service.issue(invoice.getId());

        assertThat(response.status()).isEqualTo(InvoiceStatus.ISSUED);
        assertThat(response.issuedAt()).isEqualTo(NOW);
        verify(outbox).append(eq("INVOICE"), eq(invoice.getId()), eq("invoice.issued"), anyString());
    }

    @Test
    void returnsNotFoundWhenIssuingUnknownInvoice() {
        when(invoices.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.issue("missing"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(outbox);
    }

    @Test
    void rejectsIssuingAnInvoiceThatIsNotDraft() {
        InvoiceEntity invoice = invoice();
        invoice.issue(NOW.minusSeconds(5));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.issue(invoice.getId()))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(outbox);
    }

    @Test
    void voidsAnUnpaidInvoiceAndRecordsEvent() {
        InvoiceEntity invoice = invoice();
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        var response = service.voidInvoice(invoice.getId());

        assertThat(response.status()).isEqualTo(InvoiceStatus.VOID);
        verify(outbox).append(eq("INVOICE"), eq(invoice.getId()), eq("invoice.voided"), anyString());
    }

    @Test
    void doesNotVoidPaidInvoiceOrPublishEvent() {
        InvoiceEntity invoice = invoice();
        invoice.issue(NOW.minusSeconds(10));
        invoice.markPaid(NOW.minusSeconds(5));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.voidInvoice(invoice.getId()))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(outbox);
    }

    @Test
    void appliesStablePaginationAndSortToLearnerInvoiceQuery() {
        InvoiceEntity invoice = invoice();
        when(invoices.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));

        var result = service.mine("learner-1", "fee", InvoiceStatus.DRAFT, 1, 25, "createdAt", "DESC");

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(invoice.getId());
        var pageable = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(invoices).findAll(any(org.springframework.data.jpa.domain.Specification.class), pageable.capture());
        assertThat(pageable.getValue()).isEqualTo(PageRequest.of(1, 25,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"))));
    }

    @Test
    void rejectsInvalidPaginationAndUnsupportedSortFields() {
        assertBadRequest(() -> service.mine("learner-1", null, null, -1, 25, "createdAt", "ASC"));
        assertBadRequest(() -> service.mine("learner-1", null, null, 0, 0, "createdAt", "ASC"));
        assertBadRequest(() -> service.mine("learner-1", null, null, 0, 101, "createdAt", "ASC"));
        assertBadRequest(() -> service.mine("learner-1", null, null, 0, 25, "learnerSubject", "ASC"));
        assertBadRequest(() -> service.mine("learner-1", null, null, 0, 25, "createdAt", "sideways"));
        verifyNoInteractions(invoices);
    }

    @Test
    void returnsOnlyInvoiceOwnedByRequestedLearner() {
        InvoiceEntity invoice = invoice();
        when(invoices.findByIdAndLearnerSubject(invoice.getId(), "learner-1"))
                .thenReturn(Optional.of(invoice));

        var response = service.getMine(invoice.getId(), "learner-1");

        assertThat(response.id()).isEqualTo(invoice.getId());
        verify(invoices).findByIdAndLearnerSubject(invoice.getId(), "learner-1");
    }

    @Test
    void hidesInvoicesThatBelongToAnotherLearnerAsNotFound() {
        when(invoices.findByIdAndLearnerSubject("invoice-1", "learner-2"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMine("invoice-1", "learner-2"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private InvoiceEntity invoice() {
        return InvoiceEntity.draft("learner-1", "course-1", "Course fee",
                new BigDecimal("125.50"), "EUR", NOW.minusSeconds(60));
    }

    private void assertBadRequest(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}

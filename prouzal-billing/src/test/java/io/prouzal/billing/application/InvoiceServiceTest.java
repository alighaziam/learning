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
    private static final String LEARNER = "learner-subject";
    private static final String COURSE = "course-123";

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
    void createsDraftInvoiceAndWritesOutboxEvent() {
        when(invoices.save(any(InvoiceEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CreateInvoiceRequest request = new CreateInvoiceRequest(
                LEARNER, COURSE, "  Course tuition  ", new BigDecimal("125.5000"), "EUR");

        var response = service.create(request);

        assertThat(response.status()).isEqualTo(InvoiceStatus.DRAFT);
        assertThat(response.description()).isEqualTo("Course tuition");
        assertThat(response.amount()).isEqualByComparingTo("125.5000");
        assertThat(response.currency()).isEqualTo("EUR");
        assertThat(response.createdAt()).isEqualTo(NOW);
        verify(invoices).save(argThat(invoice ->
                invoice.getLearnerSubject().equals(LEARNER)
                        && invoice.getCourseId().equals(COURSE)
                        && invoice.getStatus() == InvoiceStatus.DRAFT));
        verify(outbox).append(eq("INVOICE"), eq(response.id()), eq("invoice.created"), contains(response.id()));
    }

    @Test
    void escapesQuotesAndBackslashesInOutboxJsonPayload() {
        when(invoices.save(any(InvoiceEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        String unusualCourseId = "course-\"\\-id";

        var response = service.create(new CreateInvoiceRequest(
                LEARNER, unusualCourseId, "Course fee", new BigDecimal("10.00"), "EUR"));

        var payload = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(outbox).append(eq("INVOICE"), eq(response.id()), eq("invoice.created"), payload.capture());
        assertThat(payload.getValue()).contains("\"courseId\":", "\"amount\":\"10.00\"", "\"currency\":\"EUR\"");
        assertThat(payload.getValue()).contains("\\\"", "\\\\");
    }

    @Test
    void issuesOnlyDraftInvoiceAndRecordsEvent() {
        InvoiceEntity invoice = draft();
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        var response = service.issue(invoice.getId());

        assertThat(response.status()).isEqualTo(InvoiceStatus.ISSUED);
        assertThat(response.issuedAt()).isEqualTo(NOW);
        verify(outbox).append(eq("INVOICE"), eq(invoice.getId()), eq("invoice.issued"), contains(invoice.getId()));
    }

    @Test
    void voidsUnpaidInvoiceAndRecordsEvent() {
        InvoiceEntity invoice = draft();
        invoice.issue(NOW.minusSeconds(30));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        var response = service.voidInvoice(invoice.getId());

        assertThat(response.status()).isEqualTo(InvoiceStatus.VOID);
        verify(outbox).append(eq("INVOICE"), eq(invoice.getId()), eq("invoice.voided"), contains(invoice.getId()));
    }

    @Test
    void rejectsIssuingAnInvoiceThatIsAlreadyIssued() {
        InvoiceEntity invoice = draft();
        invoice.issue(NOW.minusSeconds(5));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.issue(invoice.getId()))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(outbox);
    }

    @Test
    void doesNotVoidPaidInvoiceOrPublishEvent() {
        InvoiceEntity invoice = draft();
        invoice.issue(NOW.minusSeconds(10));
        invoice.markPaid(NOW.minusSeconds(5));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.voidInvoice(invoice.getId()))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(outbox);
    }

    @Test
    void returnsNotFoundWhenIssuingOrVoidingUnknownInvoice() {
        when(invoices.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.issue("missing"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.voidInvoice("missing"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(outbox);
    }

    @Test
    void rejectsInvalidPagingAndSortArguments() {
        assertBadRequest(() -> service.mine(LEARNER, null, null, -1, 20, "createdAt", "DESC"));
        assertBadRequest(() -> service.mine(LEARNER, null, null, 0, 0, "createdAt", "DESC"));
        assertBadRequest(() -> service.mine(LEARNER, null, null, 0, 101, "createdAt", "DESC"));
        assertBadRequest(() -> service.mine(LEARNER, null, null, 0, 20, "learnerSubject", "DESC"));
        assertBadRequest(() -> service.mine(LEARNER, null, null, 0, 20, "createdAt", "sideways"));
        verifyNoInteractions(invoices);
    }

    @Test
    void listsOnlyTheRequestedLearnersInvoicesWithStableSort() {
        InvoiceEntity invoice = draft();
        when(invoices.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));

        var page = service.mine(LEARNER, "tuition", InvoiceStatus.DRAFT, 1, 10, "createdAt", "DESC");

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().getFirst().id()).isEqualTo(invoice.getId());
        var pageable = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(invoices).findAll(any(org.springframework.data.jpa.domain.Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(10);
        assertThat(pageable.getValue().getSort()).isEqualTo(
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id")));
    }

    @Test
    void retrievesInvoiceOnlyWhenItBelongsToTheAuthenticatedLearner() {
        InvoiceEntity invoice = draft();
        when(invoices.findByIdAndLearnerSubject(invoice.getId(), LEARNER)).thenReturn(Optional.of(invoice));
        when(invoices.findByIdAndLearnerSubject(invoice.getId(), "another-learner")).thenReturn(Optional.empty());

        assertThat(service.getMine(invoice.getId(), LEARNER).id()).isEqualTo(invoice.getId());
        assertThatThrownBy(() -> service.getMine(invoice.getId(), "another-learner"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }

    private InvoiceEntity draft() {
        return InvoiceEntity.draft(LEARNER, COURSE, "Course tuition",
                new BigDecimal("125.00"), "EUR", NOW.minusSeconds(60));
    }

    private void assertBadRequest(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }
}

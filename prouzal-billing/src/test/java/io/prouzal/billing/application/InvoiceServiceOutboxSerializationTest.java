package io.prouzal.billing.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.billing.api.dto.CreateInvoiceRequest;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import io.prouzal.kernel.outbox.OutboxService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InvoiceServiceOutboxSerializationTest {
    @Test
    void serializesSpecialCharactersInCourseIdAsValidJson() throws Exception {
        InvoiceRepository invoices = mock(InvoiceRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-25T10:15:30Z"), ZoneOffset.UTC);
        InvoiceService service = new InvoiceService(invoices, clock, outbox);
        String courseId = "course-\"quoted\"-\\path";
        when(invoices.save(any(InvoiceEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(new CreateInvoiceRequest(
                "learner-subject", courseId, "Course tuition", new BigDecimal("25.00"), "EUR"));

        var payload = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(outbox).append(eq("INVOICE"), eq(response.id()), eq("invoice.created"), payload.capture());
        var json = new ObjectMapper().readTree(payload.getValue());
        assertThat(json.path("invoiceId").asText()).isEqualTo(response.id());
        assertThat(json.path("courseId").asText()).isEqualTo(courseId);
        assertThat(json.path("amount").asText()).isEqualTo("25.00");
        assertThat(json.path("currency").asText()).isEqualTo("EUR");
    }
}

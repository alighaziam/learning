package io.prouzal.billing.api;

import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.application.InvoiceService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminBillingControllerTest {

    @Test
    void exposesPaginatedAdminSearchAndDelegatesFiltersToQueryService() {
        InvoiceService invoices = mock(InvoiceService.class);
        AdminInvoiceQueryService queries = mock(AdminInvoiceQueryService.class);
        var row = new AdminInvoiceQueryService.InvoiceRow(
                "invoice-1", "PR-123", "learner-1", "course-1",
                new BigDecimal("125.00"), "EUR", InvoiceStatus.ISSUED,
                Instant.parse("2026-12-25T10:00:00Z"));
        var expected = new PageImpl<>(List.of(row), PageRequest.of(1, 10), 21);
        when(queries.search(1, 10, InvoiceStatus.ISSUED, "java")).thenReturn(expected);
        var controller = new AdminBillingController(invoices, queries);

        var result = controller.search("java", InvoiceStatus.ISSUED, 1, 10);

        assertThat(result).isSameAs(expected);
        verify(queries).search(1, 10, InvoiceStatus.ISSUED, "java");
        verifyNoInteractions(invoices);
    }

    @Test
    void keepsAdminRoleRequirementAtControllerBoundary() {
        PreAuthorize authorization = AdminBillingController.class.getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("hasRole('ADMIN')");
    }
}

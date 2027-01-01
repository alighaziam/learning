package io.prouzal.billing.api;

import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.application.InvoiceService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.api.dto.CreateInvoiceRequest;
import io.prouzal.billing.api.dto.InvoiceResponse;
import io.prouzal.kernel.audit.AuditService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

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
        var controller = new AdminBillingController(invoices, queries, mock(AuditService.class));

        var result = controller.search("java", InvoiceStatus.ISSUED, 1, 10, mock(Authentication.class));

        assertThat(result).isSameAs(expected);
        verify(queries).search(1, 10, InvoiceStatus.ISSUED, "java");
        verifyNoInteractions(invoices);
    }

    @Test
    void auditsInvoiceCreationIssueAndVoidInsideBusinessTransactions() throws NoSuchMethodException {
        InvoiceService invoices = mock(InvoiceService.class);
        AdminInvoiceQueryService queries = mock(AdminInvoiceQueryService.class);
        AuditService audit = mock(AuditService.class);
        Authentication administrator = mock(Authentication.class);
        when(administrator.getName()).thenReturn("admin-subject");
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        InvoiceResponse created = new InvoiceResponse("invoice-1", "PR-123", "course-1", "Course fee",
                new BigDecimal("125.00"), "EUR", InvoiceStatus.DRAFT, now, null, null);
        InvoiceResponse issued = new InvoiceResponse("invoice-1", "PR-123", "course-1", "Course fee",
                new BigDecimal("125.00"), "EUR", InvoiceStatus.ISSUED, now, now, null);
        InvoiceResponse voided = new InvoiceResponse("invoice-1", "PR-123", "course-1", "Course fee",
                new BigDecimal("125.00"), "EUR", InvoiceStatus.VOID, now, now, null);
        when(invoices.create(any())).thenReturn(created);
        when(invoices.issue("invoice-1")).thenReturn(issued);
        when(invoices.voidInvoice("invoice-1")).thenReturn(voided);
        var controller = new AdminBillingController(invoices, queries, audit);

        assertThat(controller.create(new CreateInvoiceRequest("learner-1", "course-1", "Course fee",
                new BigDecimal("125.00"), "EUR"), administrator)).isSameAs(created);
        assertThat(controller.issue("invoice-1", administrator)).isSameAs(issued);
        assertThat(controller.voidInvoice("invoice-1", administrator)).isSameAs(voided);

        verify(audit).record("admin-subject", "ADMIN_INVOICE_CREATE", "INVOICE", "invoice-1",
                "SUCCESS", null, "Administrative invoice created");
        verify(audit).record("admin-subject", "ADMIN_INVOICE_ISSUE", "INVOICE", "invoice-1",
                "SUCCESS", null, "Administrative invoice issued");
        verify(audit).record("admin-subject", "ADMIN_INVOICE_VOID", "INVOICE", "invoice-1",
                "SUCCESS", null, "Administrative invoice voided");
        for (String method : List.of("create", "issue", "voidInvoice")) {
            assertThat(AdminBillingController.class.getMethod(method,
                    method.equals("create") ? new Class[]{CreateInvoiceRequest.class, Authentication.class}
                            : new Class[]{String.class, Authentication.class})
                    .getAnnotation(Transactional.class)).isNotNull();
        }
    }

    @Test
    void auditsAdminInvoiceSearchWithoutPersistingQueryOrStatus() {
        InvoiceService invoices = mock(InvoiceService.class);
        AdminInvoiceQueryService queries = mock(AdminInvoiceQueryService.class);
        AdminInvoiceReadAuditRecorder readAudit = mock(AdminInvoiceReadAuditRecorder.class);
        Authentication administrator = mock(Authentication.class);
        when(administrator.getName()).thenReturn("admin-subject");
        var expected = new PageImpl<AdminInvoiceQueryService.InvoiceRow>(List.of(), PageRequest.of(2, 15), 0);
        when(queries.search(2, 15, InvoiceStatus.PAID, "private-term")).thenReturn(expected);
        var controller = new AdminBillingController(invoices, queries, mock(AuditService.class), readAudit);

        var result = controller.search("private-term", InvoiceStatus.PAID, 2, 15, administrator);

        assertThat(result).isSameAs(expected);
        verify(readAudit).recordSearch("admin-subject", 2, 15, 0);
    }

    @Test
    void validatesAdminSearchQueryAndPaginationBounds() throws NoSuchMethodException {
        assertThat(AdminBillingController.class.isAnnotationPresent(Validated.class)).isTrue();
        var method = AdminBillingController.class.getMethod(
                "search", String.class, InvoiceStatus.class, int.class, int.class, Authentication.class);
        var parameters = method.getParameters();

        assertThat(parameters[0].getAnnotation(Size.class).max()).isEqualTo(100);
        assertThat(parameters[2].getAnnotation(Min.class).value()).isZero();
        assertThat(parameters[3].getAnnotation(Min.class).value()).isEqualTo(1);
        assertThat(parameters[3].getAnnotation(Max.class).value()).isEqualTo(100);
    }

    @Test
    void keepsAdminRoleRequirementAtControllerBoundary() {
        PreAuthorize authorization = AdminBillingController.class.getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("hasRole('ADMIN')");
    }
}

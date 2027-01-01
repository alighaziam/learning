package io.prouzal.app.admin;

import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.learning.application.AdminEnrollmentQueryService;
import io.prouzal.kernel.audit.AuditService;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.notification.application.AdminNotificationQueryService;
import io.prouzal.notification.application.NotificationCommandService;
import io.prouzal.notification.domain.model.NotificationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AdminListsControllerTest {
    private final AdminEnrollmentQueryService enrollments = mock(AdminEnrollmentQueryService.class);
    private final AdminNotificationQueryService notifications = mock(AdminNotificationQueryService.class);
    private final AdminInvoiceQueryService invoices = mock(AdminInvoiceQueryService.class);
    private final NotificationCommandService notificationCommands = mock(NotificationCommandService.class);
    private final AuditService audit = mock(AuditService.class);
    private final AdminListsController controller =
            new AdminListsController(enrollments, notifications, invoices, notificationCommands, audit);

    @Test
    void delegatesEnrollmentFiltersAndPaginationToAdminQueryService() {
        Page<AdminEnrollmentQueryService.EnrollmentRow> expected =
                new PageImpl<>(List.of(), PageRequest.of(1, 10), 0);
        when(enrollments.search(1, 10, EnrollmentStatus.ACTIVE, "alice")).thenReturn(expected);

        var result = controller.enrollments(1, 10, EnrollmentStatus.ACTIVE, "alice", administrator());

        assertThat(result).isSameAs(expected);
        verify(enrollments).search(1, 10, EnrollmentStatus.ACTIVE, "alice");
        verifyNoInteractions(notifications, invoices);
    }

    @Test
    void delegatesNotificationFiltersAndPaginationToAdminQueryService() {
        Page<AdminNotificationQueryService.NotificationRow> expected =
                new PageImpl<>(List.of(), PageRequest.of(2, 25), 0);
        when(notifications.search(2, 25, NotificationStatus.FAILED, "delivery")).thenReturn(expected);

        var result = controller.notifications(2, 25, NotificationStatus.FAILED, "delivery", administrator());

        assertThat(result).isSameAs(expected);
        verify(notifications).search(2, 25, NotificationStatus.FAILED, "delivery");
        verifyNoInteractions(enrollments, invoices);
    }

    @Test
    void allowsAdministratorsToRetryTerminalNotificationFailures() {
        var administrator = new UsernamePasswordAuthenticationToken("admin-subject", "n/a");
        controller.retryNotification("notification-1", administrator);
        verify(notificationCommands).retryTerminalFailure("notification-1");
        verify(audit).record("admin-subject", "NOTIFICATION_MANUAL_RETRY", "NOTIFICATION",
                "notification-1", "SUCCESS", null, "Manual retry requested by administrator");
        verifyNoMoreInteractions(notificationCommands, audit);
    }

    @Test
    void doesNotAuditNotificationRetryWhenTheCommandFails() {
        var administrator = new UsernamePasswordAuthenticationToken("admin-subject", "n/a");
        doThrow(new IllegalStateException("notification is not retryable"))
                .when(notificationCommands).retryTerminalFailure("notification-1");

        assertThatThrownBy(() -> controller.retryNotification("notification-1", administrator))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);

        verify(notificationCommands).retryTerminalFailure("notification-1");
        verifyNoInteractions(audit);
    }

    @Test
    void delegatesInvoiceFiltersAndPaginationToAdminQueryService() {
        Page<AdminInvoiceQueryService.InvoiceRow> expected =
                new PageImpl<>(List.of(), PageRequest.of(0, 50), 0);
        when(invoices.search(0, 50, InvoiceStatus.ISSUED, "INV-")).thenReturn(expected);

        var result = controller.invoices(0, 50, InvoiceStatus.ISSUED, "INV-", administrator());

        assertThat(result).isSameAs(expected);
        verify(invoices).search(0, 50, InvoiceStatus.ISSUED, "INV-");
        verifyNoInteractions(enrollments, notifications);
    }

    @Test
    void auditsSuccessfulAdministrativeListReadsWithoutSearchFilters() {
        AdminListReadAuditRecorder recorder = mock(AdminListReadAuditRecorder.class);
        AdminListsController audited = new AdminListsController(enrollments, notifications, invoices,
                notificationCommands, audit, recorder);
        var actor = administrator();
        Page<AdminEnrollmentQueryService.EnrollmentRow> enrollmentPage =
                new PageImpl<>(List.of(), PageRequest.of(1, 10), 30);
        Page<AdminNotificationQueryService.NotificationRow> notificationPage =
                new PageImpl<>(List.of(), PageRequest.of(0, 20), 27);
        Page<AdminInvoiceQueryService.InvoiceRow> invoicePage =
                new PageImpl<>(List.of(), PageRequest.of(2, 25), 100);
        when(enrollments.search(1, 10, EnrollmentStatus.ACTIVE, "private-search"))
                .thenReturn(enrollmentPage);
        when(notifications.search(0, 20, NotificationStatus.FAILED, "private-search"))
                .thenReturn(notificationPage);
        when(invoices.search(2, 25, InvoiceStatus.ISSUED, "private-search"))
                .thenReturn(invoicePage);

        audited.enrollments(1, 10, EnrollmentStatus.ACTIVE, "private-search", actor);
        audited.notifications(0, 20, NotificationStatus.FAILED, "private-search", actor);
        audited.invoices(2, 25, InvoiceStatus.ISSUED, "private-search", actor);

        verify(recorder).record("admin-subject", "ADMIN_ENROLLMENT_LIST_VIEWED", "ENROLLMENTS", 1, 10, 30);
        verify(recorder).record("admin-subject", "ADMIN_NOTIFICATION_LIST_VIEWED", "NOTIFICATIONS", 0, 20, 27);
        verify(recorder).record("admin-subject", "ADMIN_INVOICE_LIST_VIEWED", "INVOICES", 2, 25, 100);
    }

    private UsernamePasswordAuthenticationToken administrator() {
        return new UsernamePasswordAuthenticationToken("admin-subject", "n/a");
    }

    @Test
    void keepsAdminRoleGuardAndMethodValidationEnabled() {
        var authorization = AdminListsController.class.getAnnotation(PreAuthorize.class);
        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("hasRole('ADMIN')");
        assertThat(AdminListsController.class.getAnnotation(Validated.class)).isNotNull();
    }
}

package io.prouzal.app.admin;

import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.learning.application.AdminEnrollmentQueryService;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.notification.application.AdminNotificationQueryService;
import io.prouzal.notification.domain.model.NotificationStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/lists")
@Transactional(readOnly = true)
public class AdminListsController {
    private final AdminEnrollmentQueryService enrollments;
    private final AdminNotificationQueryService notifications;
    private final AdminInvoiceQueryService invoices;

    public AdminListsController(AdminEnrollmentQueryService enrollments,
                                AdminNotificationQueryService notifications,
                                AdminInvoiceQueryService invoices) {
        this.enrollments = enrollments;
        this.notifications = notifications;
        this.invoices = invoices;
    }

    @GetMapping("/enrollments")
    public Page<AdminEnrollmentQueryService.EnrollmentRow> enrollments(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) EnrollmentStatus status,
            @RequestParam(required = false) @Size(max = 100) String q) {
        return enrollments.search(page, size, status, q);
    }

    @GetMapping("/notifications")
    public Page<AdminNotificationQueryService.NotificationRow> notifications(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(required = false) @Size(max = 100) String q) {
        return notifications.search(page, size, status, q);
    }

    @GetMapping("/invoices")
    public Page<AdminInvoiceQueryService.InvoiceRow> invoices(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) @Size(max = 100) String q) {
        return invoices.search(page, size, status, q);
    }
}

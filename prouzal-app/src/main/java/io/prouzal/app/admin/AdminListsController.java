package io.prouzal.app.admin;

import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.learning.application.AdminEnrollmentQueryService;
import io.prouzal.kernel.audit.AuditService;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.notification.application.AdminNotificationQueryService;
import io.prouzal.notification.application.NotificationCommandService;
import io.prouzal.notification.domain.model.NotificationStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.NoSuchElementException;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/lists")
@Transactional(readOnly = true)
public class AdminListsController {
    private final AdminEnrollmentQueryService enrollments;
    private final AdminNotificationQueryService notifications;
    private final NotificationCommandService notificationCommands;
    private final AdminInvoiceQueryService invoices;
    private final AuditService audit;
    private final AdminListReadAuditRecorder readAudit;
    private static final Logger log = LoggerFactory.getLogger(AdminListsController.class);

    public AdminListsController(AdminEnrollmentQueryService enrollments,
                                AdminNotificationQueryService notifications,
                                AdminInvoiceQueryService invoices,
                                NotificationCommandService notificationCommands,
                                AuditService audit) {
        this(enrollments, notifications, invoices, notificationCommands, audit, null);
    }

    @Autowired
    public AdminListsController(AdminEnrollmentQueryService enrollments,
                                AdminNotificationQueryService notifications,
                                AdminInvoiceQueryService invoices,
                                NotificationCommandService notificationCommands,
                                AuditService audit, AdminListReadAuditRecorder readAudit) {
        this.enrollments = enrollments;
        this.notifications = notifications;
        this.invoices = invoices;
        this.notificationCommands = notificationCommands;
        this.audit = audit;
        this.readAudit = readAudit;
    }

    @GetMapping("/enrollments")
    public Page<AdminEnrollmentQueryService.EnrollmentRow> enrollments(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) EnrollmentStatus status,
            @RequestParam(required = false) @Size(max = 100) String q,
            Authentication authentication) {
        Page<AdminEnrollmentQueryService.EnrollmentRow> result = enrollments.search(page, size, status, q);
        recordListRead(authentication, "ADMIN_ENROLLMENT_LIST_VIEWED", "ENROLLMENTS", result);
        return result;
    }

    @GetMapping("/notifications")
    public Page<AdminNotificationQueryService.NotificationRow> notifications(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(required = false) @Size(max = 100) String q,
            Authentication authentication) {
        Page<AdminNotificationQueryService.NotificationRow> result = notifications.search(page, size, status, q);
        recordListRead(authentication, "ADMIN_NOTIFICATION_LIST_VIEWED", "NOTIFICATIONS", result);
        return result;
    }

    @PostMapping("/notifications/{id}/retry")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retryNotification(@PathVariable String id, Authentication authentication) {
        try {
            notificationCommands.retryTerminalFailure(id);
            audit.record(authentication.getName(), "NOTIFICATION_MANUAL_RETRY", "NOTIFICATION",
                    id, "SUCCESS", null, "Manual retry requested by administrator");
        } catch (NoSuchElementException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found", exception);
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage(), exception);
        }
    }

    private void recordListRead(Authentication authentication, String action, String scope, Page<?> result) {
        if (readAudit == null || authentication == null || authentication.getName() == null) return;
        try {
            readAudit.record(authentication.getName(), action, scope, result.getNumber(),
                    result.getSize(), result.getTotalElements());
        } catch (RuntimeException exception) {
            // The list query has completed; audit storage failure must not fail an authorized read.
            log.error("Unable to persist administrative list read audit event", exception);
        }
    }

    @GetMapping("/invoices")
    public Page<AdminInvoiceQueryService.InvoiceRow> invoices(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) @Size(max = 100) String q,
            Authentication authentication) {
        Page<AdminInvoiceQueryService.InvoiceRow> result = invoices.search(page, size, status, q);
        recordListRead(authentication, "ADMIN_INVOICE_LIST_VIEWED", "INVOICES", result);
        return result;
    }
}

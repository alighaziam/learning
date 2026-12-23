package io.prouzal.app.admin;

import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/lists")
@Transactional(readOnly = true)
public class AdminListsController {
    private final EnrollmentRepository enrollments;
    private final NotificationRepository notifications;
    private final InvoiceRepository invoices;

    public AdminListsController(EnrollmentRepository enrollments, NotificationRepository notifications, InvoiceRepository invoices) {
        this.enrollments = enrollments;
        this.notifications = notifications;
        this.invoices = invoices;
    }

    @GetMapping("/enrollments")
    public Page<EnrollmentRow> enrollments(@RequestParam(defaultValue = "0") @Min(0) int page,
                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                           @RequestParam(required = false) EnrollmentStatus status,
                                           @RequestParam(required = false) @Size(max = 100) String q) {
        return enrollments.findAll(filters(status, q, "learnerSubject", "courseId"), pageable(page, size, "enrolledAt"))
                .map(value -> new EnrollmentRow(value.getId(), value.getLearnerSubject(), value.getCourseId(), value.getStatus(), value.getEnrolledAt()));
    }

    @GetMapping("/notifications")
    public Page<NotificationRow> notifications(@RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                               @RequestParam(required = false) NotificationStatus status,
                                               @RequestParam(required = false) @Size(max = 100) String q) {
        return notifications.findAll(filters(status, q, "recipientSubject", "templateKey", "channel"), pageable(page, size, "createdAt"))
                .map(value -> new NotificationRow(value.getId(), value.getRecipientSubject(), value.getChannel(), value.getTemplateKey(), value.getStatus(), value.getAttempts(), value.getCreatedAt()));
    }

    @GetMapping("/invoices")
    public Page<InvoiceRow> invoices(@RequestParam(defaultValue = "0") @Min(0) int page,
                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                     @RequestParam(required = false) InvoiceStatus status,
                                     @RequestParam(required = false) @Size(max = 100) String q) {
        return invoices.findAll(filters(status, q, "invoiceNumber", "learnerSubject", "courseId", "description"), pageable(page, size, "createdAt"))
                .map(value -> new InvoiceRow(value.getId(), value.getInvoiceNumber(), value.getLearnerSubject(), value.getCourseId(), value.getAmount(), value.getCurrency(), value.getStatus(), value.getCreatedAt()));
    }

    private static PageRequest pageable(int page, int size, String timestamp) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, timestamp).and(Sort.by("id")));
    }

    private static <T> Specification<T> filters(Enum<?> status, String query, String... fields) {
        return (root, criteria, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            if (query != null && !query.isBlank()) {
                var term = "%" + query.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                var matches = new ArrayList<Predicate>();
                for (var field : fields) matches.add(builder.like(builder.lower(root.get(field)), term, '\\'));
                predicates.add(builder.or(matches.toArray(Predicate[]::new)));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    public record EnrollmentRow(String id, String learnerSubject, String courseId, EnrollmentStatus status, Instant enrolledAt) {}
    public record NotificationRow(String id, String recipientSubject, String channel, String templateKey, NotificationStatus status, int attempts, Instant createdAt) {}
    public record InvoiceRow(String id, String invoiceNumber, String learnerSubject, String courseId, BigDecimal amount, String currency, InvoiceStatus status, Instant createdAt) {}
}

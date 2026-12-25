package io.prouzal.billing.application;

import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class AdminInvoiceQueryService {
    private final InvoiceRepository invoices;

    public AdminInvoiceQueryService(InvoiceRepository invoices) {
        this.invoices = invoices;
    }

    public Page<InvoiceRow> search(int page, int size, InvoiceStatus status, String query) {
        validatePage(page, size);
        return invoices.findAll(filters(status, query),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))))
                .map(value -> new InvoiceRow(value.getId(), value.getInvoiceNumber(), value.getLearnerSubject(),
                        value.getCourseId(), value.getAmount(), value.getCurrency(), value.getStatus(), value.getCreatedAt()));
    }

    private static Specification<InvoiceEntity> filters(InvoiceStatus status, String query) {
        return (root, criteria, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            if (query != null && !query.isBlank()) {
                String term = escapedLike(query);
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("invoiceNumber")), term, '\\'),
                        builder.like(builder.lower(root.get("learnerSubject")), term, '\\'),
                        builder.like(builder.lower(root.get("courseId")), term, '\\'),
                        builder.like(builder.lower(root.get("description")), term, '\\')));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapedLike(String query) {
        return "%" + query.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and 100");
        }
    }

    public record InvoiceRow(String id, String invoiceNumber, String learnerSubject, String courseId,
                             BigDecimal amount, String currency, InvoiceStatus status, Instant createdAt) {}
}

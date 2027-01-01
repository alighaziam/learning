package io.prouzal.billing.api;

import io.prouzal.billing.api.dto.CreateInvoiceRequest;
import io.prouzal.billing.api.dto.InvoiceResponse;
import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.application.InvoiceService;
import io.prouzal.kernel.audit.AuditService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/v1/admin/billing/invoices")
@PreAuthorize("hasRole('ADMIN')")
public class AdminBillingController {
    private final InvoiceService service;
    private final AdminInvoiceQueryService queries;
    private final AuditService audit;

    public AdminBillingController(InvoiceService service, AdminInvoiceQueryService queries, AuditService audit) {
        this.service = service;
        this.queries = queries;
        this.audit = audit;
    }

    @GetMapping
    public Page<AdminInvoiceQueryService.InvoiceRow> search(
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.search(page, size, status, q);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public InvoiceResponse create(@Valid @RequestBody CreateInvoiceRequest request, Authentication authentication) {
        InvoiceResponse created = service.create(request);
        audit.record(authentication.getName(), "ADMIN_INVOICE_CREATE", "INVOICE", created.id(), "SUCCESS", null,
                "Administrative invoice created");
        return created;
    }

    @PostMapping("/{id}/issue")
    @Transactional
    public InvoiceResponse issue(@PathVariable String id, Authentication authentication) {
        InvoiceResponse issued = service.issue(id);
        audit.record(authentication.getName(), "ADMIN_INVOICE_ISSUE", "INVOICE", issued.id(), "SUCCESS", null,
                "Administrative invoice issued");
        return issued;
    }

    @PostMapping("/{id}/void")
    @Transactional
    public InvoiceResponse voidInvoice(@PathVariable String id, Authentication authentication) {
        InvoiceResponse voided = service.voidInvoice(id);
        audit.record(authentication.getName(), "ADMIN_INVOICE_VOID", "INVOICE", voided.id(), "SUCCESS", null,
                "Administrative invoice voided");
        return voided;
    }
}

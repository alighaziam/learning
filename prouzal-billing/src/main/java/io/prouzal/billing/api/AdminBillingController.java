package io.prouzal.billing.api;

import io.prouzal.billing.api.dto.CreateInvoiceRequest;
import io.prouzal.billing.api.dto.InvoiceResponse;
import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.application.InvoiceService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/v1/admin/billing/invoices")
@PreAuthorize("hasRole('ADMIN')")
public class AdminBillingController {
    private final InvoiceService service;
    private final AdminInvoiceQueryService queries;

    public AdminBillingController(InvoiceService service, AdminInvoiceQueryService queries) {
        this.service = service;
        this.queries = queries;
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
    public InvoiceResponse create(@Valid @RequestBody CreateInvoiceRequest request) {
        return service.create(request);
    }

    @PostMapping("/{id}/issue")
    public InvoiceResponse issue(@PathVariable String id) {
        return service.issue(id);
    }

    @PostMapping("/{id}/void")
    public InvoiceResponse voidInvoice(@PathVariable String id) {
        return service.voidInvoice(id);
    }
}

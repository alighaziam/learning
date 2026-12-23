package io.prouzal.billing.api;
import io.prouzal.billing.api.dto.CreateInvoiceRequest;
import io.prouzal.billing.api.dto.InvoiceResponse;
import io.prouzal.billing.application.InvoiceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/admin/billing/invoices")
@PreAuthorize("hasRole('ADMIN')")
public class AdminBillingController {
 private final InvoiceService service;
 public AdminBillingController(InvoiceService service){this.service=service;}
 @PostMapping @ResponseStatus(HttpStatus.CREATED)
 public InvoiceResponse create(@Valid @RequestBody CreateInvoiceRequest request){return service.create(request);}
 @PostMapping("/{id}/issue") public InvoiceResponse issue(@PathVariable String id){return service.issue(id);}
 @PostMapping("/{id}/void") public InvoiceResponse voidInvoice(@PathVariable String id){return service.voidInvoice(id);}
}

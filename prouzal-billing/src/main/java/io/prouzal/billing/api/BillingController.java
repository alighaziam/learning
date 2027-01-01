package io.prouzal.billing.api;
import io.prouzal.billing.api.dto.InvoiceResponse;
import io.prouzal.billing.application.InvoiceService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.Page;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/me/billing/invoices")
@PreAuthorize("hasRole('LEARNER')")
public class BillingController {
 private final InvoiceService service;
 public BillingController(InvoiceService service){this.service=service;}
 @GetMapping public Page<InvoiceResponse> mine(@RequestParam(required=false) String q,
  @RequestParam(required=false) InvoiceStatus status,@RequestParam(defaultValue="0") int page,
  @RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="createdAt") String sort,
  @RequestParam(defaultValue="DESC") String direction,JwtAuthenticationToken authentication){
  return service.mine(authentication.getToken().getSubject(),q,status,page,size,sort,direction);
 }
 @GetMapping("/{id}") public InvoiceResponse get(@PathVariable String id,JwtAuthenticationToken authentication){
  return service.getMine(id,authentication.getToken().getSubject());
 }
}

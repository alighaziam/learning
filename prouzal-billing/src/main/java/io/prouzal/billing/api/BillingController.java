package io.prouzal.billing.api;
import io.prouzal.billing.api.dto.InvoiceResponse;
import io.prouzal.billing.application.InvoiceService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/me/billing/invoices")
@PreAuthorize("hasRole('LEARNER')")
public class BillingController {
 private static final Logger log = LoggerFactory.getLogger(BillingController.class);
 private final InvoiceService service;
 private final InvoiceReadAuditRecorder readAudit;
 public BillingController(InvoiceService service){this(service, null);}
 @Autowired
 public BillingController(InvoiceService service, InvoiceReadAuditRecorder readAudit){
  this.service=service; this.readAudit=readAudit;
 }
 @GetMapping public Page<InvoiceResponse> mine(@RequestParam(required=false) String q,
  @RequestParam(required=false) InvoiceStatus status,@RequestParam(defaultValue="0") int page,
  @RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="createdAt") String sort,
  @RequestParam(defaultValue="DESC") String direction,JwtAuthenticationToken authentication){
  String learner = authentication.getToken().getSubject();
  Page<InvoiceResponse> result = service.mine(learner,q,status,page,size,sort,direction);
  if (readAudit != null) {
   try { readAudit.recordListRead(learner, result.getNumber(), result.getSize(), result.getNumberOfElements()); }
   catch (RuntimeException exception) { log.error("Unable to persist learner invoice list audit event", exception); }
  }
  return result;
 }
 @GetMapping("/{id}") public InvoiceResponse get(@PathVariable String id,JwtAuthenticationToken authentication){
  String learner = authentication.getToken().getSubject();
  InvoiceResponse result = service.getMine(id, learner);
  if (readAudit != null) {
   try { readAudit.recordInvoiceRead(learner, id); }
   catch (RuntimeException exception) { log.error("Unable to persist learner invoice audit event", exception); }
  }
  return result;
 }
}

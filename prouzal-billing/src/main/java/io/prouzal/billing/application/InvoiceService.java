package io.prouzal.billing.application;
import io.prouzal.billing.api.dto.CreateInvoiceRequest;
import io.prouzal.billing.api.dto.InvoiceResponse;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import io.prouzal.billing.infrastructure.persistence.specification.InvoiceSpecifications;
import io.prouzal.kernel.outbox.OutboxService;
import org.springframework.data.domain.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
@Service
@Transactional
public class InvoiceService {
 private static final Set<String> SORT_FIELDS=Set.of("createdAt","updatedAt","amount","status","invoiceNumber");
 private final InvoiceRepository invoices; private final Clock clock; private final OutboxService outbox;
 @Autowired
 public InvoiceService(InvoiceRepository invoices,OutboxService outbox){this(invoices,Clock.systemUTC(),outbox);}
 InvoiceService(InvoiceRepository invoices,Clock clock){this(invoices,clock,null);}
 InvoiceService(InvoiceRepository invoices,Clock clock,OutboxService outbox){this.invoices=invoices;this.clock=clock;this.outbox=outbox;}
 public InvoiceResponse create(CreateInvoiceRequest request){
  InvoiceEntity entity=InvoiceEntity.draft(request.learnerSubject(),request.courseId(),request.description(),
   request.amount(),request.currency(),Instant.now(clock));
  InvoiceEntity saved=invoices.save(entity);recordEvent(saved,"invoice.created");return InvoiceResponse.from(saved);
 }
 public InvoiceResponse issue(String id){
  InvoiceEntity invoice=invoices.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  invoice.issue(Instant.now(clock));recordEvent(invoice,"invoice.issued");return InvoiceResponse.from(invoice);
 }
 public InvoiceResponse voidInvoice(String id){
  InvoiceEntity invoice=invoices.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  invoice.voidInvoice(Instant.now(clock));recordEvent(invoice,"invoice.voided");return InvoiceResponse.from(invoice);
 }
 private void recordEvent(InvoiceEntity invoice,String eventType){
  if(outbox==null)return;
  String payload="{\\"invoiceId\\":"+jsonString(invoice.getId())
   +",\\"courseId\\":"+jsonString(invoice.getCourseId())
   +",\\"amount\\":"+jsonString(invoice.getAmount().toPlainString())
   +",\\"currency\\":"+jsonString(invoice.getCurrency())+"}";
  outbox.append("INVOICE",invoice.getId(),eventType,payload);
 }
 private static String jsonString(String value){
  StringBuilder escaped=new StringBuilder("\\\"");
  for(int i=0;i<value.length();i++){
   char ch=value.charAt(i);
   switch(ch){
    case '\\\"' -> escaped.append("\\\\\\\"");
    case '\\\\' -> escaped.append("\\\\\\\\");
    case '\\b' -> escaped.append("\\\\b");
    case '\\f' -> escaped.append("\\\\f");
    case '\\n' -> escaped.append("\\\\n");
    case '\\r' -> escaped.append("\\\\r");
    case '\\t' -> escaped.append("\\\\t");
    default -> {if(ch<0x20)escaped.append(String.format("\\\\u%04x",(int)ch));else escaped.append(ch);}
   }
  }
  return escaped.append('\\\"').toString();
 }
 @Transactional(readOnly=true)
 public Page<InvoiceResponse> mine(String learner,String query,InvoiceStatus status,int page,int size,String sort,String direction){
  if(page<0||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page or size");
  if(!SORT_FIELDS.contains(sort))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported sort field");
  Sort.Direction dir;
  try{dir=Sort.Direction.fromString(direction);}catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid sort direction");}
  Pageable pageable=PageRequest.of(page,size,Sort.by(dir,sort).and(Sort.by(Sort.Direction.ASC,"id")));
  return invoices.findAll(InvoiceSpecifications.matching(learner,query,status),pageable).map(InvoiceResponse::from);
 }
 @Transactional(readOnly=true)
 public InvoiceResponse getMine(String id,String learner){
  return InvoiceResponse.from(invoices.findByIdAndLearnerSubject(id,learner)
   .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)));
 }
}

package io.prouzal.billing.infrastructure.persistence.entity;
import io.prouzal.billing.domain.model.InvoiceStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
@Entity
@Table(name="BILLING_INVOICES", uniqueConstraints=@UniqueConstraint(name="UK_BILLING_INVOICE_NUMBER",columnNames="INVOICE_NUMBER"), indexes={
 @Index(name="IX_BILLING_INVOICE_LEARNER",columnList="LEARNER_SUBJECT,CREATED_AT"),
 @Index(name="IX_BILLING_INVOICE_STATUS",columnList="STATUS,CREATED_AT")})
public class InvoiceEntity {
 @Id @Column(name="ID",length=36,nullable=false) private String id;
 @Column(name="INVOICE_NUMBER",length=40,nullable=false) private String invoiceNumber;
 @Column(name="LEARNER_SUBJECT",length=255,nullable=false) private String learnerSubject;
 @Column(name="COURSE_ID",length=36,nullable=false) private String courseId;
 @Column(name="DESCRIPTION",length=500,nullable=false) private String description;
 @Column(name="AMOUNT",precision=19,scale=4,nullable=false) private BigDecimal amount;
 @org.hibernate.annotations.JdbcTypeCode(java.sql.Types.CHAR) @Column(name="CURRENCY",length=3,nullable=false) private String currency;
 @Enumerated(EnumType.STRING) @Column(name="STATUS",length=16,nullable=false) private InvoiceStatus status;
 @Column(name="CREATED_AT",nullable=false) private Instant createdAt;
 @Column(name="ISSUED_AT") private Instant issuedAt;
 @Column(name="PAID_AT") private Instant paidAt;
 @Column(name="UPDATED_AT",nullable=false) private Instant updatedAt;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected InvoiceEntity(){}
 public static InvoiceEntity draft(String learner,String course,String description,BigDecimal amount,String currency,Instant now){
  if(learner==null||learner.isBlank()||course==null||course.isBlank()) throw new IllegalArgumentException("Learner and course are required");
  if(description==null||description.isBlank()) throw new IllegalArgumentException("Description is required");
  if(amount==null||amount.signum()<=0) throw new IllegalArgumentException("Amount must be positive");
  if(currency==null||!currency.matches("[A-Z]{3}")) throw new IllegalArgumentException("Currency must be a three-letter uppercase code");
  InvoiceEntity x=new InvoiceEntity(); x.id=UUID.randomUUID().toString();
  x.invoiceNumber="PR-"+UUID.randomUUID().toString().replace("-","").substring(0,20).toUpperCase();
  x.learnerSubject=learner; x.courseId=course; x.description=description.trim(); x.amount=amount;
  x.currency=currency; x.status=InvoiceStatus.DRAFT; x.createdAt=now; x.updatedAt=now; return x;
 }
 public void issue(Instant now){if(status!=InvoiceStatus.DRAFT)throw new IllegalStateException("Only draft invoices can be issued");status=InvoiceStatus.ISSUED;issuedAt=now;updatedAt=now;}
 public void markPaid(Instant now){if(status==InvoiceStatus.PAID)return;if(status!=InvoiceStatus.ISSUED)throw new IllegalStateException("Only issued invoices can be paid");status=InvoiceStatus.PAID;paidAt=now;updatedAt=now;}
 public void voidInvoice(Instant now){if(status==InvoiceStatus.PAID)throw new IllegalStateException("Paid invoices cannot be voided");if(status==InvoiceStatus.VOID)return;status=InvoiceStatus.VOID;updatedAt=now;}
 public String getId(){return id;} public String getInvoiceNumber(){return invoiceNumber;} public String getLearnerSubject(){return learnerSubject;}
 public String getCourseId(){return courseId;} public String getDescription(){return description;} public BigDecimal getAmount(){return amount;}
 public String getCurrency(){return currency;} public InvoiceStatus getStatus(){return status;} public Instant getCreatedAt(){return createdAt;}
 public Instant getIssuedAt(){return issuedAt;} public Instant getPaidAt(){return paidAt;} public Instant getUpdatedAt(){return updatedAt;}
}

package io.prouzal.billing.api.dto;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import java.math.BigDecimal;
import java.time.Instant;
public record InvoiceResponse(String id,String invoiceNumber,String courseId,String description,BigDecimal amount,
 String currency,InvoiceStatus status,Instant createdAt,Instant issuedAt,Instant paidAt) {
 public static InvoiceResponse from(InvoiceEntity x){return new InvoiceResponse(x.getId(),x.getInvoiceNumber(),x.getCourseId(),
  x.getDescription(),x.getAmount(),x.getCurrency(),x.getStatus(),x.getCreatedAt(),x.getIssuedAt(),x.getPaidAt());}
}

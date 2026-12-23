package io.prouzal.billing.domain;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;
class InvoiceEntityTest {
 private final Instant now=Instant.parse("2026-01-01T00:00:00Z");
 @Test void followsDraftIssuedPaidLifecycle(){
  var invoice=InvoiceEntity.draft("learner","course","Course fee",new BigDecimal("25.50"),"EUR",now);
  assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.DRAFT);
  invoice.issue(now.plusSeconds(1));assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.ISSUED);
  invoice.markPaid(now.plusSeconds(2));assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
  invoice.markPaid(now.plusSeconds(3));assertThat(invoice.getPaidAt()).isEqualTo(now.plusSeconds(2));
 }
 @Test void rejectsInvalidAmountsAndCurrency(){
  assertThatIllegalArgumentException().isThrownBy(()->InvoiceEntity.draft("learner","course","Fee",BigDecimal.ZERO,"EUR",now));
  assertThatIllegalArgumentException().isThrownBy(()->InvoiceEntity.draft("learner","course","Fee",BigDecimal.ONE,"EURO",now));
 }
 @Test void paidInvoiceCannotBeVoided(){
  var invoice=InvoiceEntity.draft("learner","course","Fee",BigDecimal.ONE,"EUR",now);
  invoice.issue(now);invoice.markPaid(now);
  assertThatIllegalStateException().isThrownBy(()->invoice.voidInvoice(now.plusSeconds(1)));
 }
 @Test void voidIsIdempotentButCannotBeIssuedAgain(){
  var invoice=InvoiceEntity.draft("learner","course","Fee",BigDecimal.ONE,"EUR",now);
  invoice.voidInvoice(now.plusSeconds(1));invoice.voidInvoice(now.plusSeconds(2));
  assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.VOID);
  assertThatIllegalStateException().isThrownBy(()->invoice.issue(now.plusSeconds(3)));
 }
}
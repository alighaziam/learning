package io.prouzal.billing.infrastructure.persistence;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import io.prouzal.billing.infrastructure.persistence.specification.InvoiceSpecifications;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import java.math.BigDecimal;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;
@ContextConfiguration(classes=BillingJpaTestConfiguration.class)
@DataJpaTest(properties={"spring.datasource.url=jdbc:h2:mem:billing-it;DB_CLOSE_DELAY=-1;MODE=Oracle","spring.jpa.hibernate.ddl-auto=create-drop"})
class InvoiceRepositoryIntegrationTest {
 @Autowired InvoiceRepository invoices;
 @Test void filtersByLearnerAndStatusAndPagesResults(){
  Instant now=Instant.parse("2026-01-01T00:00:00Z");
  InvoiceEntity one=InvoiceEntity.draft("learner-a","course-1","Java course",new BigDecimal("125.00"),"EUR",now);one.issue(now);
  InvoiceEntity two=InvoiceEntity.draft("learner-a","course-2","Spring course",new BigDecimal("80.00"),"EUR",now);two.issue(now);two.markPaid(now);
  InvoiceEntity other=InvoiceEntity.draft("learner-b","course-3","Java course",new BigDecimal("50.00"),"EUR",now);other.issue(now);
  invoices.saveAll(java.util.List.of(one,two,other));
  var page=invoices.findAll(InvoiceSpecifications.matching("learner-a","course",InvoiceStatus.ISSUED),
    PageRequest.of(0,1,Sort.by(Sort.Direction.ASC,"invoiceNumber").and(Sort.by("id"))));
  assertThat(page.getTotalElements()).isEqualTo(1);
  assertThat(page.getContent()).hasSize(1);
  assertThat(page.getContent().getFirst().getLearnerSubject()).isEqualTo("learner-a");
 }
 @Test void escapesLikeWildcardsAsLiteralSearch(){
  Instant now=Instant.parse("2026-01-01T00:00:00Z");
  InvoiceEntity invoice=InvoiceEntity.draft("learner-a","course_100","100% complete",new BigDecimal("10.00"),"EUR",now);
  invoices.save(invoice);
  var page=invoices.findAll(InvoiceSpecifications.matching("learner-a","course_1",null),PageRequest.of(0,10));
  assertThat(page.getTotalElements()).isEqualTo(1);
  var wildcard=invoices.findAll(InvoiceSpecifications.matching("learner-a","course_100",null),PageRequest.of(0,10));
  assertThat(wildcard.getTotalElements()).isEqualTo(1);
 }
}
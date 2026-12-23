package io.prouzal.billing.infrastructure.persistence.repository;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Optional;
public interface InvoiceRepository extends JpaRepository<InvoiceEntity,String>,JpaSpecificationExecutor<InvoiceEntity>{
 Optional<InvoiceEntity> findByIdAndLearnerSubject(String id,String learnerSubject);
}

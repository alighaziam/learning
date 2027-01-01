package io.prouzal.kernel.audit;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;

/**
 * Append-oriented audit repository. Deliberately exposes no update or delete operations.
 */
public interface AuditEventRepository extends Repository<AuditEventEntity, String>,
        JpaSpecificationExecutor<AuditEventEntity> {

    <S extends AuditEventEntity> S save(S entity);
}

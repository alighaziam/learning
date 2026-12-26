package io.prouzal.learning.infrastructure.persistence.repository;

import io.prouzal.learning.infrastructure.persistence.entity.MathGameSessionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MathGameSessionRepository extends JpaRepository<MathGameSessionEntity, String> {
    Page<MathGameSessionEntity> findAllByLearnerSubject(String learnerSubject, Pageable pageable);
}

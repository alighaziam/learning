package io.prouzal.users.infrastructure.persistence.repository;

import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, String> {
    Optional<UserEntity> findByExternalSubject(String externalSubject);
}

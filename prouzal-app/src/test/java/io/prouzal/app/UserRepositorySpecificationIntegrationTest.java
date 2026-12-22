package io.prouzal.app;

import io.prouzal.users.domain.model.UserStatus;
import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import io.prouzal.users.infrastructure.persistence.repository.UserRepository;
import io.prouzal.users.infrastructure.persistence.specification.UserSpecifications;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserRepositorySpecificationIntegrationTest {

    @Autowired
    private UserRepository repository;

    @Test
    void combinesTextAndStatusFiltersAndAppliesDatabasePagination() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        repository.save(new UserEntity("spec-subject-1", "learner.one@example.com", "Learner One", now));
        repository.save(new UserEntity("spec-subject-2", "learner.two@example.com", "Learner Two", now));
        UserEntity suspended = new UserEntity(
                "spec-subject-3", "learner.three@example.com", "Learner Three", now);
        suspended.changeStatus(UserStatus.SUSPENDED, now.plusSeconds(1));
        repository.save(suspended);
        repository.flush();

        Page<UserEntity> firstPage = repository.findAll(
                UserSpecifications.matchingText(" LEARNER ")
                        .and(UserSpecifications.hasStatus(UserStatus.ACTIVE)),
                PageRequest.of(0, 1));

        Page<UserEntity> secondPage = repository.findAll(
                UserSpecifications.matchingText(" LEARNER ")
                        .and(UserSpecifications.hasStatus(UserStatus.ACTIVE)),
                PageRequest.of(1, 1));

        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent()).hasSize(1);
        assertThat(secondPage.getTotalElements()).isEqualTo(2);
        assertThat(secondPage.getContent()).hasSize(1);
        assertThat(firstPage.getContent().getFirst().getId())
                .isNotEqualTo(secondPage.getContent().getFirst().getId());
    }

    @Test
    void treatsLikeWildcardsAsLiteralSearchCharacters() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        repository.save(new UserEntity("wildcard-subject-1", "percent%user@example.com", "Percent User", now));
        repository.save(new UserEntity("wildcard-subject-2", "percentXuser@example.com", "Other User", now));
        repository.flush();

        Page<UserEntity> result = repository.findAll(
                UserSpecifications.matchingText("percent%"),
                PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().getEmail()).isEqualTo("percent%user@example.com");
    }
}

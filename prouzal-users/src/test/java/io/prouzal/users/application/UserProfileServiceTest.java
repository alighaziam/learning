package io.prouzal.users.application;

import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.mapper.UserMapper;\nimport io.prouzal.users.domain.model.UserStatus;\nimport org.springframework.security.access.AccessDeniedException;
import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import io.prouzal.users.infrastructure.persistence.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;\nimport static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    UserMapper userMapper;

    UserProfileService service;

    @BeforeEach
    void setUp() {
        service = new UserProfileService(userRepository, userMapper);
    }

    @Test
    void provisionsProfileForFirstAuthenticatedLogin() {
        UserEntity user = new UserEntity("oidc-subject-1", "learner@example.com", "Learner", Instant.now());
        UserProfileResponse expected = new UserProfileResponse(
                user.getId(), user.getEmail(), user.getDisplayName(), "ACTIVE",
                user.getCreatedAt(), user.getUpdatedAt());

        when(userRepository.findByExternalSubject("oidc-subject-1")).thenReturn(Optional.empty());
        when(userRepository.save(any(UserEntity.class))).thenReturn(user);
        when(userMapper.toResponse(user)).thenReturn(expected);

        UserProfileResponse actual = service.getOrProvision(
                "oidc-subject-1", "Learner@Example.com", "Learner");

        assertThat(actual).isEqualTo(expected);
        verify(userRepository).save(any(UserEntity.class));
    }

    @Test
    void refreshesProfileForReturningAuthenticatedUser() {
        UserEntity existing = new UserEntity(
                "oidc-subject-2", "old@example.com", "Old Name", Instant.now());
        when(userRepository.findByExternalSubject("oidc-subject-2"))
                .thenReturn(Optional.of(existing));
        when(userRepository.save(existing)).thenReturn(existing);
        when(userMapper.toResponse(existing)).thenReturn(new UserProfileResponse(
                existing.getId(), "new@example.com", "New Name", "ACTIVE",
                existing.getCreatedAt(), existing.getUpdatedAt()));

        UserProfileResponse response = service.getOrProvision(
                "oidc-subject-2", "NEW@example.com", "New Name");

        assertThat(response.email()).isEqualTo("new@example.com");
        assertThat(existing.getEmail()).isEqualTo("new@example.com");
        assertThat(existing.getDisplayName()).isEqualTo("Old Name");
    }
}

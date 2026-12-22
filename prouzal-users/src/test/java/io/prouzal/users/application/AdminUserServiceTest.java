package io.prouzal.users.application;

import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.mapper.UserMapper;
import io.prouzal.users.domain.model.UserStatus;
import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import io.prouzal.users.infrastructure.persistence.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    UserRepository repository;

    @Mock
    UserMapper mapper;

    AdminUserService service;

    @BeforeEach
    void setUp() {
        service = new AdminUserService(repository, mapper);
    }

    @Test
    void suspendsExistingAccount() {
        UserEntity user = new UserEntity(
                "subject-admin-test", "user@example.com", "User", Instant.now());
        when(repository.findById(user.getId())).thenReturn(Optional.of(user));
        when(repository.save(user)).thenReturn(user);
        when(mapper.toResponse(user)).thenReturn(new UserProfileResponse(
                user.getId(), user.getEmail(), user.getDisplayName(), "SUSPENDED",
                user.getCreatedAt(), user.getUpdatedAt()));

        UserProfileResponse result = service.changeStatus(user.getId(), UserStatus.SUSPENDED);

        assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        assertThat(result.status()).isEqualTo("SUSPENDED");
        verify(repository).save(user);
    }
}

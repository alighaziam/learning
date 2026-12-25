package io.prouzal.users.application;

import io.prouzal.users.api.dto.UserPageResponse;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
    void suspendsAnotherUsersAccount() {
        UserEntity user = new UserEntity(
                "subject-admin-test", "user@example.com", "User", Instant.now());
        when(repository.findById(user.getId())).thenReturn(Optional.of(user));
        when(repository.save(user)).thenReturn(user);
        when(mapper.toResponse(user)).thenReturn(new UserProfileResponse(
                user.getId(), user.getExternalSubject(), user.getEmail(), user.getDisplayName(), "SUSPENDED",
                user.getCreatedAt(), user.getUpdatedAt()));

        UserProfileResponse result = service.changeStatus(user.getId(), UserStatus.SUSPENDED, "another-admin-subject");

        assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        assertThat(result.status()).isEqualTo("SUSPENDED");
        assertThat(result.externalSubject()).isEqualTo("subject-admin-test");
        verify(repository).save(user);
    }

    @Test
    void preventsAdministratorFromSuspendingTheirOwnAccount() {
        UserEntity user = new UserEntity(
                "subject-admin-test", "admin@example.com", "Admin", Instant.now());
        when(repository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.changeStatus(
                user.getId(), UserStatus.SUSPENDED, user.getExternalSubject()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value())
                        .isEqualTo(409));

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(repository, never()).save(any(UserEntity.class));
    }

    @Test
    void allowsAdministratorToReactivateTheirOwnAccount() {
        UserEntity user = new UserEntity(
                "subject-admin-test", "admin@example.com", "Admin", Instant.now());
        user.changeStatus(UserStatus.SUSPENDED, Instant.now());
        when(repository.findById(user.getId())).thenReturn(Optional.of(user));
        when(repository.save(user)).thenReturn(user);
        when(mapper.toResponse(user)).thenReturn(new UserProfileResponse(
                user.getId(), user.getExternalSubject(), user.getEmail(), user.getDisplayName(), "ACTIVE",
                user.getCreatedAt(), user.getUpdatedAt()));

        UserProfileResponse result = service.changeStatus(
                user.getId(), UserStatus.ACTIVE, user.getExternalSubject());

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(result.status()).isEqualTo("ACTIVE");
        verify(repository).save(user);
    }

    @Test
    void searchesUsingCombinedTextAndStatusSpecification() {
        when(repository.findAll(
                org.mockito.ArgumentMatchers.<Specification<UserEntity>>any(),
                any(Pageable.class))).thenReturn(Page.empty(PageRequest.of(0, 20)));

        UserPageResponse result = service.search(" learner ", UserStatus.ACTIVE, 0, 20);

        assertThat(result.items()).isEmpty();
        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(20);
        verify(repository).findAll(
                org.mockito.ArgumentMatchers.<Specification<UserEntity>>any(),
                any(Pageable.class));
    }
}

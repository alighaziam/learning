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
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.Optional;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
    void accessChecksRejectSuspendedAccountsAndAllowNewUsers() {
        UserEntity suspended = new UserEntity("suspended", "user@example.com", "User", Instant.now());
        suspended.changeStatus(UserStatus.SUSPENDED, Instant.now());
        when(userRepository.findByExternalSubject("suspended")).thenReturn(Optional.of(suspended));
        when(userRepository.findByExternalSubject("new-user")).thenReturn(Optional.empty());
        assertThat(service.canAccess("suspended")).isFalse();
        assertThat(service.canAccess("new-user")).isTrue();
        assertThat(service.canAccess(null)).isFalse();
    }

    @Test
    void provisionsProfileForFirstAuthenticatedLogin() {
        UserEntity user = new UserEntity("oidc-subject-1", "learner@example.com", "Learner", Instant.now());
        UserProfileResponse expected = new UserProfileResponse(
                user.getId(), "oidc-subject-1", user.getEmail(), user.getDisplayName(), "ACTIVE",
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
    void normalizesEmailWithRootLocaleWhenProvisioningANewUser() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            when(userRepository.findByExternalSubject("oidc-new-locale")).thenReturn(Optional.empty());
            when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(userMapper.toResponse(any(UserEntity.class))).thenAnswer(invocation -> {
                UserEntity user = invocation.getArgument(0);
                return new UserProfileResponse(user.getId(), user.getExternalSubject(), user.getEmail(),
                        user.getDisplayName(), "ACTIVE", user.getCreatedAt(), user.getUpdatedAt());
            });

            UserProfileResponse response = service.getOrProvision(
                    "oidc-new-locale", "IDENTITY@EXAMPLE.COM", "Learner");

            assertThat(response.email()).isEqualTo("identity@example.com");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void refreshesEmailButPreservesExistingDisplayNameForReturningUser() {
        UserEntity existing = new UserEntity(
                "oidc-subject-2", "old@example.com", "Old Name", Instant.now());
        when(userRepository.findByExternalSubject("oidc-subject-2"))
                .thenReturn(Optional.of(existing));
        when(userRepository.save(existing)).thenReturn(existing);
        when(userMapper.toResponse(existing)).thenReturn(new UserProfileResponse(
                existing.getId(), "oidc-subject-2", "new@example.com", "Old Name", "ACTIVE",
                existing.getCreatedAt(), existing.getUpdatedAt()));

        UserProfileResponse response = service.getOrProvision(
                "oidc-subject-2", "NEW@example.com", "New Name");

        assertThat(response.email()).isEqualTo("new@example.com");
        assertThat(existing.getEmail()).isEqualTo("new@example.com");
        assertThat(existing.getDisplayName()).isEqualTo("Old Name");
    }

    @Test
    void normalizesEmailWithRootLocaleRegardlessOfServerLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            UserEntity existing = new UserEntity(
                    "oidc-locale", "old@example.com", "Learner", Instant.now());
            when(userRepository.findByExternalSubject("oidc-locale")).thenReturn(Optional.of(existing));
            when(userRepository.save(existing)).thenReturn(existing);
            when(userMapper.toResponse(existing)).thenReturn(new UserProfileResponse(
                    existing.getId(), "oidc-locale", "identity@example.com", "Learner", "ACTIVE",
                    existing.getCreatedAt(), existing.getUpdatedAt()));

            service.getOrProvision("oidc-locale", "IDENTITY@EXAMPLE.COM", "Learner");

            assertThat(existing.getEmail()).isEqualTo("identity@example.com");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void rejectsProvisioningForSuspendedAccount() {
        UserEntity suspended = new UserEntity(
                "oidc-suspended", "suspended@example.com", "Suspended", Instant.now());
        suspended.changeStatus(UserStatus.SUSPENDED, Instant.now());
        when(userRepository.findByExternalSubject("oidc-suspended"))
                .thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> service.getOrProvision(
                "oidc-suspended", "suspended@example.com", "Suspended"))
                .isInstanceOf(AccessDeniedException.class);

        verify(userRepository, never()).save(any(UserEntity.class));
    }

    @Test
    void rejectsDisplayNameUpdateForSuspendedAccount() {
        UserEntity suspended = new UserEntity(
                "oidc-suspended", "suspended@example.com", "Suspended", Instant.now());
        suspended.changeStatus(UserStatus.SUSPENDED, Instant.now());
        when(userRepository.findByExternalSubject("oidc-suspended"))
                .thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> service.updateDisplayName("oidc-suspended", "New Name"))
                .isInstanceOf(AccessDeniedException.class);

        verify(userRepository, never()).save(any(UserEntity.class));
    }
}

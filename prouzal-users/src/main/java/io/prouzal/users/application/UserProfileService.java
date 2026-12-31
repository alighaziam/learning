package io.prouzal.users.application;

import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.mapper.UserMapper;
import io.prouzal.users.domain.model.UserStatus;
import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import io.prouzal.users.infrastructure.persistence.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

@Service
public class UserProfileService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final Clock clock;

    @Autowired
    public UserProfileService(UserRepository userRepository, UserMapper userMapper) {
        this(userRepository, userMapper, Clock.systemUTC());
    }

    UserProfileService(UserRepository userRepository, UserMapper userMapper, Clock clock) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean canAccess(String subject) {
        if (subject == null || subject.isBlank()) {
            return false;
        }
        return userRepository.findByExternalSubject(subject)
                .map(user -> user.getStatus() == UserStatus.ACTIVE)
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<String> findEmailBySubject(String subject) {
        if (subject == null || subject.isBlank()) return java.util.Optional.empty();
        return userRepository.findByExternalSubject(subject)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .map(UserEntity::getEmail);
    }

    @Transactional
    public UserProfileResponse updateDisplayName(String subject, String displayName) {
        if (displayName == null || displayName.isBlank() || displayName.length() > 160) {
            throw new IllegalArgumentException("Display name must contain 1 to 160 characters");
        }
        UserEntity user = userRepository.findByExternalSubject(subject)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "User profile not found"));
        ensureActive(user);
        user.updateProfile(user.getEmail(), displayName.trim(), clock.instant());
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    public UserProfileResponse getOrProvision(String subject, String email, String displayName) {
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("Authenticated identity subject is required");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Authenticated identity email is required");
        }
        String safeName = displayName == null || displayName.isBlank() ? email : displayName.trim();
        Instant now = clock.instant();

        UserEntity user = userRepository.findByExternalSubject(subject)
                .map(existing -> {
                    ensureActive(existing);
                    existing.updateEmail(email.trim().toLowerCase(Locale.ROOT), now);
                    return existing;
                })
                .orElseGet(() -> new UserEntity(subject, email.trim().toLowerCase(Locale.ROOT), safeName, now));

        return userMapper.toResponse(userRepository.save(user));
    }

    private void ensureActive(UserEntity user) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("This user account is not active");
        }
    }
}

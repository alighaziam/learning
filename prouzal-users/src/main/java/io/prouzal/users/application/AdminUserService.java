package io.prouzal.users.application;

import io.prouzal.kernel.audit.AuditService;
import io.prouzal.users.api.dto.UserPageResponse;
import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.mapper.UserMapper;
import io.prouzal.users.domain.model.UserStatus;
import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import io.prouzal.users.infrastructure.persistence.repository.UserRepository;
import io.prouzal.users.infrastructure.persistence.specification.UserSpecifications;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.Objects;

@Service
public class AdminUserService {

    private final UserRepository repository;
    private final UserMapper mapper;
    private final Clock clock;
    private final AuditService auditService;

    @Autowired
    public AdminUserService(UserRepository repository, UserMapper mapper, AuditService auditService) {
        this(repository, mapper, auditService, Clock.systemUTC());
    }

    AdminUserService(UserRepository repository, UserMapper mapper, AuditService auditService, Clock clock) {
        this.repository = repository;
        this.mapper = mapper;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public UserPageResponse search(String query, UserStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Page must be non-negative and size must be between 1 and 100");
        }
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        String term = query == null ? "" : query.trim();
        Page<UserEntity> result = repository.findAll(
                UserSpecifications.matchingText(term).and(UserSpecifications.hasStatus(status)),
                pageable);
        return new UserPageResponse(
                result.getContent().stream().map(mapper::toResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public UserProfileResponse get(String id) {
        return mapper.toResponse(findUser(id));
    }

    @Transactional
    public UserProfileResponse changeStatus(String id, UserStatus status, String actorSubject) {
        UserEntity user = findUser(id);
        if (status == UserStatus.SUSPENDED && Objects.equals(user.getExternalSubject(), actorSubject)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You cannot suspend your own account");
        }
        UserStatus previousStatus = user.getStatus();
        user.changeStatus(status, clock.instant());
        UserEntity saved = repository.save(user);
        auditService.record(actorSubject, "USER_STATUS_CHANGED", "USER", saved.getId(),
                "SUCCESS", null, "from=" + previousStatus.name() + ";to=" + status.name());
        return mapper.toResponse(saved);
    }

    private UserEntity findUser(String id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}

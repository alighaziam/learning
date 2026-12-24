package io.prouzal.users.api.dto;

import java.time.Instant;

public record UserProfileResponse(
        String id,
        String externalSubject,
        String email,
        String displayName,
        String status,
        Instant createdAt,
        Instant updatedAt
) {
}

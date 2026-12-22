package io.prouzal.users.api.dto;

import java.util.List;

public record UserPageResponse(
        List<UserProfileResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}

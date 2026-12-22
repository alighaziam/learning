package io.prouzal.users.api.dto;

import io.prouzal.users.domain.model.UserStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(@NotNull UserStatus status) {
}

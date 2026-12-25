package io.prouzal.users.api;

import io.prouzal.users.api.dto.UpdateUserStatusRequest;
import io.prouzal.users.api.dto.UserPageResponse;
import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.AdminUserService;
import io.prouzal.users.domain.model.UserStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    @GetMapping
    public UserPageResponse search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.search(q, status, page, size);
    }

    @GetMapping("/{id}")
    public UserProfileResponse get(@PathVariable String id) {
        return service.get(id);
    }

    @PatchMapping("/{id}/status")
    public UserProfileResponse changeStatus(
            @PathVariable String id,
            @Valid @RequestBody UpdateUserStatusRequest request,
            JwtAuthenticationToken authentication) {
        return service.changeStatus(id, request.status(), authentication.getToken().getSubject());
    }
}

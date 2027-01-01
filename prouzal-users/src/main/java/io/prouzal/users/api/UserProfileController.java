package io.prouzal.users.api;

import io.prouzal.users.api.dto.UpdateMyProfileRequest;
import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.UserProfileService;
import io.prouzal.users.application.port.AuthenticatedIdentity;
import io.prouzal.users.application.port.CurrentIdentityProvider;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/users", produces = MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("isAuthenticated()")
public class UserProfileController {

    private final UserProfileService userProfileService;
    private final CurrentIdentityProvider currentIdentityProvider;

    public UserProfileController(
            UserProfileService userProfileService,
            CurrentIdentityProvider currentIdentityProvider) {
        this.userProfileService = userProfileService;
        this.currentIdentityProvider = currentIdentityProvider;
    }

    @GetMapping("/me")
    public UserProfileResponse currentUser() {
        AuthenticatedIdentity identity = currentIdentityProvider.currentIdentity();
        return userProfileService.getOrProvision(
                identity.subject(), identity.email(), identity.displayName());
    }

    @PatchMapping("/me")
    public UserProfileResponse updateMyProfile(@Valid @RequestBody UpdateMyProfileRequest request) {
        AuthenticatedIdentity identity = currentIdentityProvider.currentIdentity();
        return userProfileService.updateDisplayName(identity.subject(), request.displayName());
    }
}

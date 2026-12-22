package io.prouzal.users.api;

import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.UserProfileService;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/users", produces = MediaType.APPLICATION_JSON_VALUE)
public class UserProfileController {

    private final UserProfileService userProfileService;

    public UserProfileController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @GetMapping("/me")
    public UserProfileResponse currentUser(JwtAuthenticationToken authentication) {
        var jwt = authentication.getToken();
        String name = jwt.getClaimAsString("name");
        if (name == null || name.isBlank()) {
            name = jwt.getClaimAsString("preferred_username");
        }
        return userProfileService.getOrProvision(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                name
        );
    }
}

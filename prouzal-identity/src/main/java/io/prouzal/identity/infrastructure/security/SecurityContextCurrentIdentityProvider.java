package io.prouzal.identity.infrastructure.security;

import io.prouzal.users.application.port.AuthenticatedIdentity;
import io.prouzal.users.application.port.CurrentIdentityProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class SecurityContextCurrentIdentityProvider implements CurrentIdentityProvider {

    @Override
    public AuthenticatedIdentity currentIdentity() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !authentication.isAuthenticated()
                || jwtAuthentication.getToken().getSubject() == null
                || jwtAuthentication.getToken().getSubject().isBlank()) {
            throw new IllegalStateException("A validated OIDC access token is required");
        }

        var jwt = jwtAuthentication.getToken();
        String displayName = jwt.getClaimAsString("name");
        if (displayName == null || displayName.isBlank()) {
            displayName = jwt.getClaimAsString("preferred_username");
        }
        return new AuthenticatedIdentity(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                displayName
        );
    }
}

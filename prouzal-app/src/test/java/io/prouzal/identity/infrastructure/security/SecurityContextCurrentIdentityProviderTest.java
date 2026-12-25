package io.prouzal.identity.infrastructure.security;

import io.prouzal.users.application.port.AuthenticatedIdentity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityContextCurrentIdentityProviderTest {

    private final SecurityContextCurrentIdentityProvider provider =
            new SecurityContextCurrentIdentityProvider();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void mapsValidatedJwtSubjectEmailAndDisplayName() {
        authenticate(jwt("user-123", "person@example.org", "A Person", "person"));

        AuthenticatedIdentity identity = provider.currentIdentity();

        assertThat(identity).isEqualTo(new AuthenticatedIdentity(
                "user-123", "person@example.org", "A Person"));
    }

    @Test
    void fallsBackToPreferredUsernameWhenDisplayNameIsMissing() {
        authenticate(jwt("user-456", "other@example.org", null, "other-user"));

        AuthenticatedIdentity identity = provider.currentIdentity();

        assertThat(identity.displayName()).isEqualTo("other-user");
        assertThat(identity.subject()).isEqualTo("user-456");
    }

    @Test
    void rejectsRequestsWithoutJwtAuthentication() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(provider::currentIdentity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("validated OIDC access token");
    }

    private void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private Jwt jwt(String subject, String email, String name, String username) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(subject)
                .claim("email", email)
                .claim("name", name)
                .claim("preferred_username", username)
                .issuedAt(now.minusSeconds(1))
                .expiresAt(now.plusSeconds(60))
                .build();
    }
}

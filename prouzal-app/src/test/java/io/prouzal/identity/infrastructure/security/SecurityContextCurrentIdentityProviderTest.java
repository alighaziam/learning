package io.prouzal.identity.infrastructure.security;

import io.prouzal.users.application.port.AuthenticatedIdentity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;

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

    @Test
    void rejectsJwtAuthenticationThatIsNotAuthenticated() {
        JwtAuthenticationToken authentication = authenticatedToken(
                jwt("user-789", "person@example.org", "A Person", "person"));
        authentication.setAuthenticated(false);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        assertThatThrownBy(provider::currentIdentity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("validated OIDC access token");
    }

    @Test
    void rejectsJwtWithoutSubject() {
        authenticate(jwt(null, "person@example.org", "A Person", "person"));

        assertThatThrownBy(provider::currentIdentity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("validated OIDC access token");
    }

    private void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(authenticatedToken(jwt));
    }

    private JwtAuthenticationToken authenticatedToken(Jwt jwt) {
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("FACTOR_BEARER")));
    }

    private Jwt jwt(String subject, String email, String name, String username) {
        Instant now = Instant.now();
        var builder = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("email", email)
                .claim("name", name)
                .claim("preferred_username", username)
                .issuedAt(now.minusSeconds(1))
                .expiresAt(now.plusSeconds(60));
        if (subject != null) {
            builder.subject(subject);
        }
        return builder.build();
    }
}
